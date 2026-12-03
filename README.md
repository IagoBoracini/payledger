# PayLedger

Carteira digital com ledger de dupla entrada e Pix **simulado**.

> Em desenvolvimento. O Pix é uma simulação para fins de estudo; não há integração com o Banco Central.

## Stack

Java 25 · Spring Boot 4 · Spring Security · Spring Data JPA · PostgreSQL · Flyway · Docker

## Como rodar (desenvolvimento)

```bash
docker compose up -d
cd backend
./mvnw spring-boot:run
```

Health check: http://localhost:8080/actuator/health