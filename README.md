# PayLedger

![CI](https://github.com/IagoBoracini/payledger/actions/workflows/ci.yml/badge.svg)

Carteira digital com **ledger de dupla entrada** e **Pix simulado**, construída para demonstrar consistência financeira em uma API REST: dinheiro nunca aparece nem some, pedidos repetidos não cobram duas vezes e operações simultâneas não corrompem o saldo.

> Projeto de portfólio. O Pix é uma simulação para fins de estudo; não há integração com o Banco Central nem dinheiro real.

## O que o projeto resolve

Sistemas financeiros precisam de três garantias que um CRUD comum não oferece:

- **Rastreabilidade:** todo movimento de dinheiro é registrado como lançamentos de débito e crédito que se equilibram.
- **Idempotência:** se o cliente reenviar o mesmo pedido (queda de rede, clique duplo), a transferência acontece uma única vez.
- **Concorrência:** duas operações na mesma conta ao mesmo tempo não podem sobrescrever o saldo uma da outra.

## Stack

Java 25 · Spring Boot 4 · Spring Security (JWT) · Spring Data JPA / Hibernate · PostgreSQL 16 · Flyway · JUnit 5 · Testcontainers · Docker Compose · GitHub Actions · JavaScript (front-end sem framework)

## Arquitetura

```mermaid
flowchart LR
    Client[Cliente] -->|Bearer JWT| API[API Spring Boot]
    API --> Auth[Cadastro e login]
    API --> Transfer[TransferService<br/>idempotencia e retry]
    Transfer --> Ledger[LedgerService<br/>transacao atomica]
    Ledger --> DB[(PostgreSQL)]
    Auth --> DB
```

Modelo de dados do ledger:

```mermaid
erDiagram
    USERS ||--o| ACCOUNTS : possui
    USERS ||--o{ TRANSACTIONS : cria
    TRANSACTIONS ||--|{ LEDGER_ENTRIES : contem
    ACCOUNTS ||--o{ LEDGER_ENTRIES : recebe
```

Cada operação gera **uma transação** com **dois lançamentos** de mesmo valor: um débito e um crédito. Depósitos usam uma conta de sistema como contrapartida, então a regra de equilíbrio vale para tudo.

## Endpoints

| Método | Rota | Autenticação | Descrição |
|---|---|---|---|
| POST | `/api/auth/register` | não | Cria usuário e conta |
| POST | `/api/auth/login` | não | Devolve o token JWT |
| GET | `/api/me` | sim | Dados do usuário autenticado |
| GET | `/api/accounts/me` | sim | Saldo da conta do usuário |
| GET | `/api/accounts/me/statement` | sim | Extrato paginado (`page` e `size`, máximo de 100 por página) |
| POST | `/api/accounts/me/deposit` | sim | Depósito simulado |
| POST | `/api/transfers` | sim | Transferência (exige o cabeçalho `Idempotency-Key`) |
| GET | `/actuator/health` | não | Health check |

Erros padronizados (ProblemDetail): `400` dados inválidos, `401` sem token ou credenciais inválidas, `404` conta inexistente, `409` conflito, `422` saldo insuficiente ou chave de idempotência reutilizada com dados diferentes.

## Como rodar

Pré-requisitos: Java 25, Docker.

```bash
docker compose up -d
cd backend
./mvnw spring-boot:run        # Windows: .\mvnw.cmd spring-boot:run
```

A API sobe em `http://localhost:8080`. Em qualquer ambiente real, defina `JWT_SECRET` com pelo menos 32 caracteres; o valor padrão serve apenas para desenvolvimento.

### Front-end

O front-end fica em `frontend/` (HTML, CSS e JavaScript puro, sem etapa de build). Com a API rodando, sirva a pasta com o servidor que já vem no JDK:

```bash
cd frontend
jwebserver -p 5173
```

Abra `http://localhost:5173`. A porta 5173 é a origem liberada no CORS da API; para outra origem, defina `CORS_ALLOWED_ORIGINS`. O endereço da API está em `frontend/js/config.js`.

Telas: entrar e criar conta, e o painel com saldo, depósito, transferência (com `Idempotency-Key` gerada na tela, para que um reenvio após falha de rede não duplique a operação) e extrato paginado.

### Exemplo de uso

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Ana","email":"ana@exemplo.com","cpf":"12345678901","password":"senha-forte-123"}'

curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"ana@exemplo.com","password":"senha-forte-123"}'

curl -X POST http://localhost:8080/api/accounts/me/deposit \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"amountCents":10000}'

curl -X POST http://localhost:8080/api/transfers \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: $(uuidgen)" \
  -H "Content-Type: application/json" \
  -d '{"toAccountId":"<id-da-conta-destino>","amountCents":3000,"description":"jantar"}'
```

Valores são sempre em **centavos**.

## Testes

```bash
cd backend
./mvnw verify
```

São 35 testes, entre unitários e de integração. Os de integração rodam contra um **PostgreSQL real** iniciado pelo Testcontainers (é preciso ter o Docker aberto). Os mesmos testes rodam no GitHub Actions a cada Pull Request.

Destaques:

- 40 transferências simultâneas a partir da mesma conta: nenhum centavo some ou aparece, e a conta nunca fica negativa.
- 6 pedidos simultâneos com a mesma `Idempotency-Key`: apenas uma transferência é criada.
- Fluxo completo de cadastro, login e rota protegida.

## Decisões técnicas

- **Dinheiro em centavos (`BIGINT`):** evita erro de arredondamento de `float` e `double`.
- **Ledger de dupla entrada, só com `INSERT`:** lançamentos nunca são editados ou apagados (`@Immutable`). Correções são novas transações.
- **Regras também no banco:** `CHECK` impede saldo negativo em contas de usuário, valor de lançamento menor ou igual a zero e direção inválida. Uma segunda proteção além do código.
- **Travamento otimista (`@Version`) com nova tentativa:** quando duas operações colidem na mesma conta, a segunda é refeita até 3 vezes; se ainda falhar, devolve `409`.
- **Idempotência:** o cabeçalho `Idempotency-Key` é obrigatório nas transferências e fica gravado com restrição de unicidade por usuário. Mesma chave com os mesmos dados devolve a transação original (`200`); com dados diferentes, `422`.
- **Origem da transferência nunca vem no pedido:** é sempre a conta do dono do token, então ninguém movimenta a conta de outra pessoa.
- **Segurança:** senhas com BCrypt, JWT assinado (HS256) e sem sessão no servidor, login com resposta genérica para não revelar quais e-mails existem.
- **Banco versionado com Flyway:** cada mudança de schema é uma migração numerada.

## Limitações conhecidas

- O depósito é simulado e não tem limite diário.
- Não há limitação de taxa (rate limiting) nas rotas de login e cadastro.
- A transferência usa o ID da conta de destino; chaves Pix simuladas ainda não existem.
- O token JWT fica no `localStorage` do navegador: é simples, mas ficaria exposto a roubo caso houvesse uma falha de XSS. Por isso os textos vindos da API são inseridos na tela com `textContent`.

## Roadmap

- [x] Ledger de dupla entrada com testes de integração
- [x] Cadastro, login e API protegida por JWT
- [x] Idempotência e controle de concorrência
- [x] Testes automáticos no GitHub Actions
- [x] Extrato paginado
- [ ] Documentação interativa da API (OpenAPI)
- [ ] Chaves Pix simuladas
- [ ] Docker completo e deploy
- [x] Front-end em JavaScript puro (login, cadastro, saldo, depósito, transferência e extrato)
- [ ] Opcional: reescrever o front-end em React com TypeScript

## Licença

MIT