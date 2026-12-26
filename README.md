<div align="center">

# Baia

**API SaaS multi-tenant para gestão de projetos e tarefas, com um schema PostgreSQL por organização.**

![Java](https://img.shields.io/badge/Java-21-16324a)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED)

</div>

![Quadro de tarefas](docs/screenshots/quadro.png)

## Sumário

- [Destaques](#destaques)
- [Telas](#telas)
- [Arquitetura](#arquitetura)
- [Como executar](#como-executar)
- [Uso da API](#uso-da-api)
- [Regras de negócio](#regras-de-negócio)
- [Segurança](#segurança)
- [Configuração](#configuração)
- [Testes e CI](#testes-e-ci)
- [Produção e limitações](#produção-e-limitações)
- [Próximos passos](#próximos-passos)

## Destaques

| Recurso | Descrição |
|---|---|
| Multi-tenancy | Um schema por organização, resolvido a partir do JWT |
| Autenticação | Access token JWT e refresh token rotativo, com detecção de reuso |
| Autorização | Papéis `PLATFORM_ADMIN`, `TENANT_ADMIN` e `MEMBER`, conferidos no banco a cada requisição |
| Gestão | Projetos, tarefas com responsável, prioridade e prazo, filtros e comentários |
| Planos | FREE, PRO e ENTERPRISE, com limites protegidos contra concorrência |
| Consistência | Bloqueio otimista obrigatório nas edições |
| Auditoria | Registro gravado na mesma transação da operação |
| Observabilidade | Actuator, métricas Prometheus e logs correlacionados |

**Stack:** Java 21, Spring Boot 4, Spring Security, Spring Data JPA, PostgreSQL 16, Flyway, JUnit 5, Testcontainers, Docker e GitHub Actions. A interface web é uma página estática em HTML, CSS e JavaScript, sem etapa de build.

## Telas

A interface abre em `http://localhost:8080`. As capturas usam dados de demonstração com a API simulada.

### Login
![Tela de login](docs/screenshots/login.png)

### Edição de tarefa e comentários
![Edição de tarefa](docs/screenshots/tarefa.png)

### Equipe
![Tela de equipe](docs/screenshots/equipe.png)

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

O tenant vem do JWT. Um usuário não consegue trocar de organização pelo header `X-Tenant-ID`; apenas o `PLATFORM_ADMIN` o usa para escolher uma.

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
├── user           usuários e membros da organização
├── project        projetos
├── task           tarefas e comentários
├── audit          trilha de auditoria
└── common         erros, paginação e validações
```

## Como executar

**Pré-requisitos:** Docker com Docker Compose. Para rodar fora do container, também o JDK 21.

```bash
cp .env.example .env   # JWT_SECRET (mín. 32) e senha do admin (mín. 12)
docker compose up --build
```

Verifique com `curl http://localhost:8080/actuator/health`.

Para desenvolvimento:

```bash
docker compose up db -d
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

No Windows: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`.

> **Atenção:** o profile `dev` usa segredo e senha públicos. Não o use em ambiente acessível por terceiros.

## Uso da API

```bash
# 1. Cadastrar uma organização (a resposta traz o accessToken)
curl -X POST http://localhost:8080/api/auth/register-tenant \
  -H 'Content-Type: application/json' \
  -d '{"tenantName":"Acme","slug":"acme","adminUsername":"ana","adminPassword":"senha-segura-123"}'

TOKEN="<accessToken>"

# 2. Criar um projeto
curl -X POST http://localhost:8080/api/projects \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"Site novo"}'

# 3. Criar uma tarefa
curl -X POST http://localhost:8080/api/projects/<projectId>/tasks \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"title":"Publicar landing page","priority":"HIGH","dueDate":"2027-01-15"}'

# 4. Editar (envie a version lida)
curl -X PUT http://localhost:8080/api/tasks/<taskId> \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"title":"Publicar landing page","priority":"MEDIUM","version":0}'
```

A documentação interativa fica em `/swagger-ui.html`. Ela vem ligada no profile `dev`; no Docker, defina `API_DOCS_ENABLED=true`.

### Endpoints

| Método | Caminho | Descrição | Acesso |
|---|---|---|---|
| POST | `/api/auth/register-tenant` | Cadastra organização e administrador | Público |
| POST | `/api/auth/login` | Autentica | Público |
| POST | `/api/auth/refresh` | Renova os tokens | Refresh token |
| POST | `/api/auth/logout` | Encerra a sessão | Refresh token |
| GET | `/api/me` | Usuário atual | Autenticado |
| POST | `/api/me/password` | Troca a senha | Autenticado |
| GET | `/api/tenant` | Plano e consumo | Tenant |
| GET | `/api/members` | Usuários ativos (id e nome) | Tenant |
| GET, POST | `/api/users` | Lista e cria usuários | `TENANT_ADMIN` |
| PATCH, DELETE | `/api/users/{id}` | Altera ou remove | `TENANT_ADMIN` |
| GET, POST | `/api/projects` | Lista e cria projetos | Tenant |
| GET, PUT | `/api/projects/{id}` | Consulta e altera | Tenant |
| DELETE | `/api/projects/{id}` | Remove projeto e tarefas | Administradores |
| GET, POST | `/api/projects/{id}/tasks` | Lista e cria tarefas | Tenant |
| GET | `/api/tasks/mine` | Minhas tarefas | Tenant |
| GET, PUT | `/api/tasks/{id}` | Consulta e altera | Tenant |
| DELETE | `/api/tasks/{id}` | Remove a tarefa | Criador ou administradores |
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

As listagens aceitam `page` e `size` (máximo 100). A lista de organizações não é paginada. Os erros seguem o RFC 9457 (`application/problem+json`).

## Regras de negócio

| Plano | Usuários | Projetos |
|---|---:|---:|
| FREE | 5 | 3 |
| PRO | 50 | 100 |
| ENTERPRISE | Ilimitado | Ilimitado |

- Ultrapassar um limite retorna `402`.
- Um `MEMBER` só exclui as tarefas que criou.
- `PUT` de tarefa e projeto exige `version`: ausente retorna `400`, desatualizada retorna `409`.
- **Filtros de tarefas:** `status`, `priority`, `assigneeId`, `q`, `dueBefore` e `overdue`.
- **Ordenação:** `sort` (`createdAt`, `updatedAt`, `dueDate`, `title`) e `dir` (`asc`, `desc`).
- Comentários são apagados com a tarefa, e o texto não é copiado para a auditoria.

## Segurança

- Senhas com BCrypt, limitadas a 72 bytes.
- Papel e situação do usuário são lidos do banco a cada requisição. Rebaixar, desativar ou remover alguém vale imediatamente, mesmo com um access token ainda não expirado.
- Operações de administração de usuários travam o tenant e reconferem o autor, evitando que rebaixamentos simultâneos deixem a organização sem administrador.
- Refresh tokens armazenados somente como hash SHA-256; o reuso de um token rotacionado revoga todas as sessões.
- Troca de senha e desativação de usuário revogam os refresh tokens.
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

Os testes de integração usam Testcontainers e exigem Docker em execução. Cobrem isolamento entre tenants, concorrência, sessões, permissões, revogação de acesso, auditoria e provisionamento. O GitHub Actions executa o build, os testes e a imagem Docker.

## Produção e limitações

- Cache de tenants e rate limit são locais a cada instância. Com várias réplicas, considere Redis ou um API gateway.
- Atrás de proxy, configure `server.forward-headers-strategy=native`.
- A conferência do usuário custa uma consulta por requisição autenticada.
- O nome de usuário é único em toda a plataforma.
- Clientes devem fazer uma renovação de token por vez.
- Com muitos tenants, rode as migrations em um job separado.
- Cada resposta traz `X-Request-ID`, e os logs mostram `[requestId|tenant|user]`.

## Próximos passos

- [x] Documentação OpenAPI/Swagger
- [x] Interface web (login, quadro e equipe)
- [x] Comentários, edição de tarefas e responsáveis na interface
- [ ] Login por e-mail e convite de usuários
- [ ] Desativação de usuários, troca de senha e auditoria na interface
- [ ] Filtros de tarefas na interface
- [ ] Histórico de alterações por tarefa
