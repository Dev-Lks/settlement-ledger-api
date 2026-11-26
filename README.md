# Settlement Ledger API

API REST em **Java 21 + Spring Boot 3.5** para livro-razão financeiro, controle de saldos, lançamentos idempotentes, transferências atômicas entre contas e exportação CSV de auditoria.

## Arquitetura & Diferenciais Técnicos

- **Java 21 (LTS) & Spring Boot 3.5.7**
- **Segurança & RBAC**: autenticação stateless com **Spring Security + JWT** (`ADMIN` cria contas; `OPERATOR` consulta e executa lançamentos/transferências)
- **Idempotência**: proteção via cabeçalho `Idempotency-Key` com índice único no banco para evitar duplicidade em retentativas
- **Consistência Transacional**: `@Transactional` + `PESSIMISTIC_WRITE` com ordenação determinística de locks para prevenir *deadlocks* em transferências concorrentes + `@Version` para controle otimista
- **Persistência & Migrações**: **Spring Data JPA + Flyway** (`V1__init_ledger_schema.sql`), compatível com **PostgreSQL 16** (perfil `postgres`) e **H2** (dev/testes)
- **Documentação & Qualidade**: **Springdoc OpenAPI / Swagger UI**, **Bean Validation**, tratamento global de erros (`@RestControllerAdvice`), **JUnit 5 + Mockito + MockMvc** e **GitHub Actions CI**

## Endpoints Principais

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| `POST` | `/api/auth/register` | Público | Cadastro de usuário e emissão de JWT |
| `POST` | `/api/auth/login` | Público | Login e emissão de JWT |
| `POST` | `/api/accounts` | `ADMIN` | Cria conta ledger (`code`, `ownerName`, `currency`) |
| `GET` | `/api/accounts` | Autenticado | Lista contas e saldos |
| `POST` | `/api/accounts/{code}/entries` | Autenticado | Lança `CREDIT` ou `DEBIT` com `Idempotency-Key` |
| `GET` | `/api/accounts/{code}/entries` | Autenticado | Extrato paginado da conta |
| `GET` | `/api/accounts/{code}/statement.csv` | Autenticado | Exporta extrato auditável em CSV |
| `POST` | `/api/transfers` | Autenticado | Transferência atômica entre contas com `Idempotency-Key` |

## Como Rodar

### Docker Compose (API + PostgreSQL 16)
```bash
docker compose up --build
```
Swagger UI disponível em `http://localhost:8080/swagger-ui.html`.

### Localmente com Maven Wrapper
```bash
./mvnw spring-boot:run
```

### Testes Automatizados
```bash
./mvnw test
```
