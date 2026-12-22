# Baia

**API SaaS multi-tenant para gestão de projetos e tarefas, em que cada organização tem seu próprio schema no PostgreSQL.**

`Java 21` · `Spring Boot 4` · `PostgreSQL 16` · `Flyway` · `JWT` · `Docker` · `Testcontainers`

## Sumário

- [Visão geral](#visão-geral)
- [Telas](#telas)
- [Arquitetura](#arquitetura)
- [Começando](#começando)
- [Exemplos de uso](#exemplos-de-uso)
- [Endpoints](#endpoints)
- [Regras de negócio](#regras-de-negócio)
- [Segurança](#segurança)
- [Configuração](#configuração)
- [Testes e CI](#testes-e-ci)
- [Produção](#produção)
- [Próximos passos](#próximos-passos)

## Visão geral

A Baia atende várias organizações em uma única instância, mantendo os dados de cada uma isolados.

| Recurso | Descrição |
|---|---|
| Multi-tenancy | Um schema por organização |
| Autenticação | Access token JWT e refresh token com rotação |
| Papéis | `PLATFORM_ADMIN`, `TENANT_ADMIN` e `MEMBER` |
| Projetos e tarefas | Responsável, prioridade, prazo, filtros, ordenação e comentários |
| Planos | FREE, PRO e ENTERPRISE, com limites de uso |
| Auditoria | Registro na mesma transação da operação |
| Observabilidade | Actuator, métricas Prometheus e logs correlacionados |

## Telas

A interface web abre em `http://localhost:8080`. As imagens usam dados de demonstração com a API simulada.

| Login | Equipe |
|---|---|
| ![Tela de login](docs/screenshots/login.png) | ![Tela de equipe](docs/screenshots/equipe.png) |

![Quadro de tarefas](docs/screenshots/quadro.png)

![Edição de tarefa com comentários](docs/screenshots/tarefa.png)

## Arquitetura

```mermaid
flowchart LR
    C[Cliente] --> R[RequestIdFilter]
    R --> L[RateLimitFilter]
    L --> J[JwtAuthenticationFilter]
    J --> T[TenantFilter]
    T --> A[Controllers e Services]
    A --> H[Hibernate multi-tenant]
    H --> P[(public<br>tenants, users, refresh_tokens)]
    H --> S[(tenant_slug<br>projects, tasks, comments, audit)]
```

O tenant vem do JWT. Usuários de um tenant não conseguem trocar de contexto pelo header `X-Tenant-ID`; apenas o `PLATFORM_ADMIN` o usa para escolher uma organização.

```mermaid
erDiagram
    TENANT ||--o{ USER : possui
    USER ||--o{ REFRESH_TOKEN : mantem
    PROJECT ||--o{ TASK : contem
    TASK ||--o{ TASK_COMMENT : recebe
```

```text
src/main/java/com/portfolio/baia
├── auth           login, sessões e refresh tokens
├── multitenancy   resolução do schema por requisição
├── security       JWT, autorização e rate limit
├── tenant         cadastro, planos e provisionamento
├── user           usuários da organização
├── project        projetos
├── task           tarefas e comentários
├── audit          trilha de auditoria
└── common         erros, paginação e validações
```

## Começando

**Pré-requisitos:** Docker com Docker Compose. Para rodar fora do container, também o JDK 21.

### Com Docker Compose

```bash
cp .env.example .env   # preencha JWT_SECRET (mín. 32) e a senha do admin (mín. 12)
docker compose up --build
```

A API responde em `http://localhost:8080`. Confira com `curl http://localhost:8080/actuator/health`.

### Em desenvolvimento

```bash
docker compose up db -d
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

No Windows, use `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`.

> **Atenção:** o profile `dev` usa segredo e senha públicos. Nunca o use em um ambiente acessível por terceiros.

## Exemplos de uso

Os valores abaixo são ilustrativos.

### 1. Cadastrar uma organização

```bash
curl -X POST http://localhost:8080/api/auth/register-tenant \
  -H 'Content-Type: application/json' \
  -d '{"tenantName":"Acme","slug":"acme","adminUsername":"ana","adminPassword":"senha-segura-123"}'
```

```json
{
  "accessToken": "<jwt>",
  "refreshToken": "<token>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "role": "TENANT_ADMIN",
  "tenant": "acme"
}
```

### 2. Criar um projeto

```bash
TOKEN="<accessToken>"
curl -X POST http://localhost:8080/api/projects \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"Site novo","description":"Redesign"}'
```

### 3. Criar e filtrar tarefas

```bash
curl -X POST http://localhost:8080/api/projects/<projectId>/tasks \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"title":"Publicar landing page","priority":"HIGH","dueDate":"2027-01-15"}'

curl "http://localhost:8080/api/projects/<projectId>/tasks?priority=HIGH&sort=dueDate&dir=asc" \
  -H "Authorization: Bearer $TOKEN"
```

### 4. Consultar plano e consumo

```bash
curl http://localhost:8080/api/tenant -H "Authorization: Bearer $TOKEN"
```

```json
{
  "name": "Acme",
  "slug": "acme",
  "plan": "FREE",
  "users": { "used": 1, "limit": 5 },
  "projects": { "used": 1, "limit": 3 }
}
```

Os erros seguem o RFC 9457 (`application/problem+json`).

## Endpoints

A documentação interativa (Swagger UI) fica em `http://localhost:8080/swagger-ui.html`. Ela vem ligada no profile `dev`; no Docker, defina `API_DOCS_ENABLED=true` no `.env`. Use **Authorize** para informar o access token.

| Método | Caminho | Descrição | Acesso |
|---|---|---|---|
| POST | `/api/auth/register-tenant` | Cadastra organização e administrador | Público |
| POST | `/api/auth/login` | Autentica | Público |
| POST | `/api/auth/refresh` | Renova os tokens | Refresh token |
| POST | `/api/auth/logout` | Encerra a sessão | Refresh token |
| GET | `/api/me` | Usuário atual | Autenticado |
| POST | `/api/me/password` | Troca a senha | Autenticado |
| GET | `/api/tenant` | Plano e consumo | Tenant |
| GET, POST | `/api/users` | Lista (paginada) e cria usuários | `TENANT_ADMIN` |
| PATCH, DELETE | `/api/users/{id}` | Altera ou remove | `TENANT_ADMIN` |
| GET, POST | `/api/projects` | Lista e cria projetos | Tenant |
| GET, PUT | `/api/projects/{id}` | Consulta e altera | Tenant |
| DELETE | `/api/projects/{id}` | Remove projeto e tarefas | Administradores |
| GET, POST | `/api/projects/{id}/tasks` | Lista e cria tarefas | Tenant |
| GET | `/api/tasks/mine` | Minhas tarefas | Tenant |
| GET, PUT, DELETE | `/api/tasks/{id}` | Consulta, altera e remove | Tenant |
| PATCH | `/api/tasks/{id}/status` | Muda o status | Tenant |
| GET, POST | `/api/tasks/{id}/comments` | Lista e cria comentários | Tenant |
| PUT | `/api/comments/{id}` | Edita comentário | Autor |
| DELETE | `/api/comments/{id}` | Remove comentário | Autor ou administradores |
| GET | `/api/audit` | Auditoria | `TENANT_ADMIN` |
| GET | `/api/admin/tenants` | Lista organizações | `PLATFORM_ADMIN` |
| PATCH | `/api/admin/tenants/{id}/status` | Ativa ou desativa | `PLATFORM_ADMIN` |
| PATCH | `/api/admin/tenants/{id}/plan` | Muda o plano | `PLATFORM_ADMIN` |
| GET | `/actuator/health`, `/actuator/info` | Saúde e informações | Público |
| GET | `/actuator/prometheus` | Métricas | `PLATFORM_ADMIN` |

## Regras de negócio

| Plano | Usuários | Projetos |
|---|---:|---:|
| FREE | 5 | 3 |
| PRO | 50 | 100 |
| ENTERPRISE | Ilimitado | Ilimitado |

- Ultrapassar um limite retorna `402`. A linha do tenant é travada durante a verificação.
- **Filtros de tarefas:** `status`, `priority`, `assigneeId`, `q`, `dueBefore` e `overdue`.
- **Ordenação:** `sort` (`createdAt`, `updatedAt`, `dueDate`, `title`) e `dir` (`asc`, `desc`).
- **Edição concorrente:** envie o campo `version` no `PUT`; uma versão antiga retorna `409`.
- **Comentários:** são apagados junto com a tarefa, e o texto não é copiado para a auditoria.

## Segurança

- Senhas com BCrypt, limitadas a 72 bytes.
- Refresh tokens armazenados somente como hash SHA-256.
- O reuso de um token já rotacionado revoga todas as sessões do usuário.
- Troca de senha e desativação de usuário revogam as sessões.
- Rate limit por IP em login, refresh e cadastro.

## Configuração

| Variável ou propriedade | Padrão | Descrição |
|---|---|---|
| `JWT_SECRET` | obrigatória | Chave de assinatura, com 32 caracteres ou mais |
| `BOOTSTRAP_ADMIN_USERNAME` | vazio | Primeiro administrador da plataforma |
| `BOOTSTRAP_ADMIN_PASSWORD` | vazio | Senha com 12 caracteres ou mais |
| `app.security.jwt.expiration` | `15m` | Duração do access token |
| `app.security.refresh-token.expiration` | `14d` | Duração do refresh token |
| `app.tenants.cache-ttl` | `5s` | Cache do tenant |
| `app.tenants.provisioning-timeout` | `15m` | Prazo para liberar cadastros interrompidos |
| `app.rate-limit.login-per-minute` | `10` | Limite de login por IP |
| `app.rate-limit.refresh-per-minute` | `30` | Limite de refresh por IP |
| `app.rate-limit.register-per-hour` | `5` | Limite de cadastro por IP |

## Testes e CI

```bash
./mvnw verify
```

Os testes de integração usam Testcontainers e exigem o Docker em execução. Eles cobrem isolamento entre tenants, concorrência, sessões, permissões, auditoria e provisionamento. O GitHub Actions roda o build, os testes e a imagem Docker.

## Produção

- O cache de tenants e o rate limit são locais a cada instância. Com várias réplicas, considere Redis ou um API gateway.
- Atrás de proxy, configure `server.forward-headers-strategy=native`.
- Access tokens já emitidos valem até expirar.
- Clientes devem fazer uma renovação de token por vez.
- Com muitos tenants, rode as migrations em um job separado.
- Cada resposta traz `X-Request-ID`, e os logs mostram `[requestId|tenant|user]`.

## Próximos passos

- [x] Documentação OpenAPI/Swagger
- [ ] Login por e-mail e convite de usuários
- [x] Interface web (login, quadro de tarefas e equipe)
- [x] Comentários, edição de tarefas e responsáveis na interface
