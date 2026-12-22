# SmartRoute architecture notes

See the README for the diagram. This file explains the decisions you should be able to defend in an interview.

## Request path
Client -> API Gateway (JWT check, rate limit, request id) -> Spring Cloud LoadBalancer picks an instance from the Eureka registry -> service -> its own MySQL schema -> response back through the gateway, which writes one audit row.

## Why these choices
| Decision | Reason |
|---|---|
| Eureka plus `lb://service-id` routes | No IP addresses in config; instances can start, stop and scale without changing the gateway |
| WebFlux gateway | Spring Cloud Gateway is reactive, and the Redis rate limiter is reactive too |
| HS256 JWT with one shared secret | Simplest to run locally and explain; production would use RS256 and a JWKS endpoint so only user-service holds the signing key |
| JWT validated in the gateway and in each service | Defence in depth: a service is still safe if someone reaches it directly |
| `/internal/**` plus `X-Internal-Key` | Service-to-service calls that the gateway never exposes |
| Database per service, no cross-schema foreign keys | Each service owns its data; others use its REST API |
| Compensating release instead of a distributed transaction | `@Transactional` covers one database; if order saving fails after stock was reserved, order-service releases the stock |
| Idempotency key on payments | A retried request returns the stored payment instead of charging twice |
| Eureka self-preservation off | Dead instances disappear in seconds, which makes demos clear; turn it on in real environments |
| Monitoring inside the gateway | The gateway already sees every request, so no extra microservice is needed |

## Failure behaviour
- Service down: the load balancer finds no instance, the circuit breaker's fallback returns a JSON 503.
- Slow service: the 3 second time limiter fires, then the same fallback.
- Too many requests: Redis token bucket per client IP, HTTP 429.
- Redis down: the rate limiter fails open (requests are allowed) rather than blocking all traffic.

## Known limitations
See the README, section 9.
