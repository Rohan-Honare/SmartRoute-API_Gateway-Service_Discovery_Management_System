# Screenshots checklist

Capture these after the whole stack is running (light mode unless stated). Save them in `documentation/screenshots/` and link the best ones from the README.

## Infrastructure
- [ ] Eureka dashboard with every service registered, `product-service` showing two instances (8082 and 8092)
- [ ] Eureka dashboard after stopping one product instance (instance removed)
- [ ] `docker compose ps` showing MySQL and Redis healthy
- [ ] MySQL Workbench showing the five schemas (`user_db`, `product_db`, `order_db`, `payment_db`, `gateway_db`)

## Gateway behaviour (terminal or Postman)
- [ ] Login response with the JWT (blur the token)
- [ ] `GET /api/users/me` without a token (401) and with a token (200)
- [ ] USER token on an admin endpoint (403)
- [ ] Ten requests showing `X-Served-By` alternating between two ports
- [ ] Gateway log lines showing the instance ports
- [ ] Rate limit burst: 200 responses followed by 429
- [ ] Circuit breaker fallback: 503 JSON with the fallback message
- [ ] Postman Collection Runner result for folders 01 to 05

## Dashboard
- [ ] Login page (light and dark)
- [ ] Admin dashboard with stat cards and charts
- [ ] Service Registry with expanded instances
- [ ] Service Monitoring with health cards, including one OFFLINE service
- [ ] API Gateway Monitoring (traffic chart, status codes, top endpoints)
- [ ] Request Logs with filters applied
- [ ] Analytics
- [ ] User Management with the role dialog
- [ ] Product Management with the create form
- [ ] Order Management with the new order and pay dialogs
- [ ] Payment Management
- [ ] Profile and Settings with the theme selector
- [ ] Mobile layout (375 px) with the sidebar drawer open
- [ ] A toast notification and a confirmation dialog

## Tests
- [ ] `mvn verify` output for each module showing the test summary
- [ ] `npm run build` output
