# Backend

Java 21 / Spring Boot Maven reactor. It contains the API Gateway, the operational Backup Service, a shared common module and six business services (Identity, Profile, Catalog, Booking, Review and Notification).

## Architecture and API

The API Gateway is the client entry point. Domain services own their data; service-to-service calls use HTTP DTOs or RabbitMQ events rather than shared database access. Review is a separate service.

See [service architecture](../docs/architecture/service-architecture.md), the [API catalog](../docs/API_DOCUMENTATION.md), [external API guide](../docs/API_INTEGRATION_GUIDE.md), [architecture](../docs/ARCHITECTURE.md) and [development status](../docs/DEVELOPMENT_STATUS.md).

## Source layout

Each service has its own `src/main/java` and `src/test/java` trees. Java code is grouped by controller, DTO, entity, repository, security, service, client/configuration and exception responsibilities where applicable.

Booking, Catalog, Profile and Review use interfaces under `port` for calls to other services. HTTP clients implement those interfaces. Business rules report `BusinessException` with an error code. The shared HTTP handler maps that code to a status and problem response. Spring Data and JPA remain in use within each owning module.

`JwtTestKeys` is shared through the test-scoped `common` test JAR. Build dependent services with `-am` from the reactor so the fixture is available.

## Build, test and run

Prerequisites and all local commands are documented in the repository [development guide](../docs/DEVELOPMENT_GUIDE.md) and [deployment guide](../docs/DEPLOYMENT_GUIDE.md). For external consumers, use the [API integration guide](../docs/API_INTEGRATION_GUIDE.md); do not connect clients directly to service ports.

The root `docker-compose.yml` binds development ports to loopback, including MySQL (`3306`) and RabbitMQ (`5672`, management UI `15672`) by default. Backup and the Gateway management port stay on the Docker network. See the [local port mappings](../docs/DEPLOYMENT_GUIDE.md#local-ports).
