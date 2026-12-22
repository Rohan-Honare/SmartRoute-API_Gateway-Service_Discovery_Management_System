package com.smartroute.gateway.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EurekaRegistryServiceTest {

    private static final String SAMPLE = """
            {
              "applications": {
                "versions__delta": "1",
                "apps__hashcode": "UP_3_",
                "application": [
                  {
                    "name": "PRODUCT-SERVICE",
                    "instance": [
                      {
                        "instanceId": "product-service:8082",
                        "hostName": "192.168.1.5",
                        "app": "PRODUCT-SERVICE",
                        "ipAddr": "192.168.1.5",
                        "status": "UP",
                        "port": {"$": 8082, "@enabled": "true"},
                        "homePageUrl": "http://192.168.1.5:8082/",
                        "healthCheckUrl": "http://192.168.1.5:8082/actuator/health",
                        "leaseInfo": {
                          "renewalIntervalInSecs": 5,
                          "durationInSecs": 15,
                          "registrationTimestamp": 1766030400000,
                          "lastRenewalTimestamp": 1766030457000
                        }
                      },
                      {
                        "instanceId": "product-service:8092",
                        "hostName": "192.168.1.5",
                        "status": "DOWN",
                        "port": {"$": 8092, "@enabled": "true"},
                        "healthCheckUrl": "http://192.168.1.5:8092/actuator/health"
                      }
                    ]
                  },
                  {
                    "name": "USER-SERVICE",
                    "instance": {
                      "instanceId": "user-service:8081",
                      "hostName": "localhost",
                      "status": "UP",
                      "port": {"$": 8081, "@enabled": "true"},
                      "healthCheckUrl": "http://localhost:8081/actuator/health",
                      "leaseInfo": {"renewalIntervalInSecs": 5, "durationInSecs": 15}
                    }
                  }
                ]
              }
            }
            """;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesArrayAndSingleObjectInstances() throws Exception {
        JsonNode root = mapper.readTree(SAMPLE);

        Map<String, List<EurekaInstance>> parsed = EurekaRegistryService.parseApplications(root);

        assertThat(parsed.keySet()).containsExactly("product-service", "user-service");
        List<EurekaInstance> products = parsed.get("product-service");
        assertThat(products).hasSize(2);
        EurekaInstance first = products.get(0);
        assertThat(first.instanceId()).isEqualTo("product-service:8082");
        assertThat(first.host()).isEqualTo("192.168.1.5");
        assertThat(first.port()).isEqualTo(8082);
        assertThat(first.status()).isEqualTo("UP");
        assertThat(first.healthCheckUrl()).isEqualTo("http://192.168.1.5:8082/actuator/health");
        assertThat(first.renewalIntervalSeconds()).isEqualTo(5);
        assertThat(first.leaseDurationSeconds()).isEqualTo(15);
        assertThat(first.registeredAt()).isEqualTo(Instant.ofEpochMilli(1766030400000L));
        assertThat(products.get(1).status()).isEqualTo("DOWN");
        assertThat(products.get(1).registeredAt()).isNull();

        List<EurekaInstance> users = parsed.get("user-service");
        assertThat(users).hasSize(1);
        assertThat(users.get(0).port()).isEqualTo(8081);
        assertThat(users.get(0).serviceId()).isEqualTo("user-service");
    }

    @Test
    void singleApplicationObjectIsAlsoAccepted() throws Exception {
        JsonNode root = mapper.readTree("""
                {"applications":{"application":{"name":"ORDER-SERVICE","instance":
                  {"hostName":"h","status":"UP","port":8083}}}}
                """);
        Map<String, List<EurekaInstance>> parsed = EurekaRegistryService.parseApplications(root);
        assertThat(parsed).containsKey("order-service");
        assertThat(parsed.get("order-service").get(0).port()).isEqualTo(8083);
        assertThat(parsed.get("order-service").get(0).instanceId()).isEqualTo("order-service:8083");
    }

    @Test
    void emptyRegistryGivesNoServices() throws Exception {
        JsonNode root = mapper.readTree("{\"applications\":{\"versions__delta\":\"1\"}}");
        assertThat(EurekaRegistryService.parseApplications(root)).isEmpty();
    }

    @Test
    void derivesServiceStatus() {
        assertThat(EurekaRegistryService.deriveServiceStatus(2, 2)).isEqualTo("UP");
        assertThat(EurekaRegistryService.deriveServiceStatus(2, 1)).isEqualTo("DEGRADED");
        assertThat(EurekaRegistryService.deriveServiceStatus(2, 0)).isEqualTo("DOWN");
        assertThat(EurekaRegistryService.deriveServiceStatus(0, 0)).isEqualTo("OFFLINE");
    }

    @Test
    void parsesHealthBody() throws Exception {
        JsonNode body = mapper.readTree("""
                {"status":"DOWN","components":{"db":{"status":"UP"},"redis":{"status":"DOWN"},"ping":{}}}
                """);
        EurekaRegistryService.HealthResult result = EurekaRegistryService.parseHealthBody(body, false);
        assertThat(result.status()).isEqualTo("DOWN");
        assertThat(result.components()).containsEntry("db", "UP")
                .containsEntry("redis", "DOWN")
                .containsEntry("ping", "UNKNOWN");
        assertThat(EurekaRegistryService.normalizeHealth("OUT_OF_SERVICE")).isEqualTo("DOWN");
    }
}
