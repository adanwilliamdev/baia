# 🚀 Baia

API SaaS multi-tenant desenvolvida com **Java 21, Spring Boot 4 e PostgreSQL**, com isolamento de dados por schema, autenticação JWT, gerenciamento de sessões e controle de acesso baseado em papéis (RBAC).

A aplicação permite criar e gerenciar múltiplos tenants em uma única instância, mantendo os dados de cada organização isolados em schemas independentes do PostgreSQL.

## ✨ Funcionalidades

- 🏢 **Multi-tenancy:** isolamento de dados por schema no PostgreSQL.
- 🔐 **Autenticação JWT:** access tokens de curta duração e refresh tokens com rotação.
- 🔄 **Gerenciamento de sessões:** revogação de sessões, detecção de reutilização de tokens e logout.
- 👥 **Controle de acesso (RBAC):** permissões para administradores da plataforma, administradores de tenants e membros.
- 📦 **Gestão de projetos:** criação, edição, exclusão e listagem paginada.
- 📋 **Gestão de tarefas:** atribuição de responsáveis, prioridades, prazos e controle de status, com filtros (prioridade, busca textual, atrasadas, prazo) e ordenação.
- 💬 **Comentários em tarefas:** discussão por tarefa, com edição só pelo autor e moderação por administradores.
- 💳 **Planos SaaS:** FREE, PRO e ENTERPRISE, com limites de usuários e projetos.
- 📝 **Auditoria:** registro transacional de operações realizadas por usuários.
- ⚡ **Cache de tenants:** diretório com TTL configurável e invalidação de cache.
- 🔄 **Migrations independentes:** Flyway para o schema público e para cada tenant.
- 📊 **Observabilidade:** Spring Boot Actuator, métricas Prometheus e logs correlacionados (`requestId`, tenant e usuário em cada linha).
- 🧹 **Auto-recuperação do onboarding:** cadastros interrompidos têm o slug liberado automaticamente.
- 🤖 **CI:** GitHub Actions executa build e testes (com Testcontainers) a cada push e pull request.
- 📄 **Tratamento padronizado de erros:** respostas compatíveis com RFC 9457.
- 🧪 **Testes automatizados:** testes unitários e de integração com Testcontainers.

## 🏗️ Arquitetura

O sistema utiliza a estratégia **Schema-per-Tenant**, na qual cada organização possui seu próprio schema no PostgreSQL.

```text
PostgreSQL
│
├── public
│   ├── users
│   ├── tenants
│   ├── refresh_tokens
│   └── flyway_schema_history
│
├── tenant_acme
│   ├── projects
│   ├── tasks
│   ├── audit_events
│   └── flyway_schema_history
│
└── tenant_globex
    ├── projects
    ├── tasks
    ├── audit_events
    └── flyway_schema_history
```

### Isolamento multi-tenant

- Usuários e registros de tenants ficam centralizados no schema `public`.
- Cada tenant possui suas próprias tabelas de projetos, tarefas e auditoria.
- O tenant é identificado a partir das informações do JWT.
- O `TenantFilter` valida o contexto e define o schema da requisição.
- O `TenantIdentifierResolver` e o `SchemaMultiTenantConnectionProvider` controlam a resolução do schema.
- O PostgreSQL utiliza `search_path` para direcionar as operações ao schema correto.
- O header `X-Tenant-ID` não permite alterar livremente o contexto de uma sessão autenticada.

### Fluxo de autenticação

1. O usuário realiza login sem precisar informar um tenant.
2. O servidor valida as credenciais.
3. O JWT recebe as informações de identificação do tenant, quando aplicável.
4. O `TenantFilter` identifica o contexto da requisição.
5. O schema correspondente é selecionado para executar as operações.
6. O acesso aos recursos é validado conforme o papel do usuário.

## 🔐 Segurança e controle de acesso

O sistema implementa três níveis de acesso:

| Papel | Permissões |
|---|---|
| `PLATFORM_ADMIN` | Gerenciamento global de tenants e planos |
| `TENANT_ADMIN` | Gerenciamento de usuários e auditoria do próprio tenant |
| `MEMBER` | Acesso aos recursos operacionais do tenant |

### Gerenciamento de tokens

O gerenciamento de sessões utiliza dois tipos de token:

- **Access Token:** JWT com duração configurável.
- **Refresh Token:** token opaco, armazenado no banco somente em formato hash SHA-256.

Recursos de segurança:

- Rotação de refresh tokens.
- Detecção de reutilização de tokens já rotacionados (tokens revogados por logout ou troca de senha só retornam 401).
- Revogação de todas as sessões em caso de reutilização detectada.
- Revogação de sessões após alteração de senha.
- Revogação de sessões ao desabilitar um usuário.
- Logout com invalidação do refresh token.

## 💳 Planos e limites

Os planos possuem limites de usuários e projetos por organização.

| Plano | Usuários | Projetos |
|---|---:|---:|
| FREE | 5 | 3 |
| PRO | 50 | 100 |
| ENTERPRISE | Ilimitado | Ilimitado |

- O plano FREE é atribuído automaticamente durante o cadastro.
- Somente o `PLATFORM_ADMIN` pode alterar o plano de um tenant.
- O sistema verifica os limites antes de permitir novas operações. A verificação trava a linha do tenant (`SELECT ... FOR UPDATE`) até o fim da transação, então requisições simultâneas não ultrapassam o limite.
- Ao ultrapassar um limite, a API retorna HTTP `402 Payment Required`.

Os limites são centralizados no enum `Plan`.

## 📋 Gestão de projetos e tarefas

### Projetos

- Criação, edição e exclusão.
- Listagem paginada.
- Filtros por status.
- Isolamento por tenant.

### Tarefas

- Criação vinculada a projetos.
- Atribuição de responsáveis.
- Controle de prioridade e prazo.
- Atualização de status.
- Listagem de tarefas atribuídas ao usuário autenticado.
- Filtros combináveis: `status`, `priority`, `assigneeId`, `q` (busca em título e descrição, sem diferenciar maiúsculas; `%` e `_` são literais), `dueBefore` (`yyyy-MM-dd`) e `overdue=true` (prazo vencido e não concluídas). `/api/tasks/mine` aceita os mesmos filtros, exceto `assigneeId`.
- Ordenação com `sort` (`createdAt`, `updatedAt`, `dueDate`, `title`) e `dir` (`asc`/`desc`); campos fora da lista retornam 400. Há desempate estável por `createdAt`.
- Paginação dos resultados.

### Edição concorrente

Projetos e tarefas têm o campo `version`. Envie-o no `PUT` para receber `409` se o registro tiver mudado desde a leitura.

### Comentários

- Qualquer usuário do tenant lê e comenta nas tarefas.
- Só o **autor** edita o comentário.
- O **autor** ou um administrador (`TENANT_ADMIN`/`PLATFORM_ADMIN`) remove.
- Comentários saem em ordem cronológica e são apagados junto com a tarefa (`ON DELETE CASCADE`).
- A auditoria registra o evento (`COMMENT`) com o vínculo à tarefa, sem copiar o texto.

## 📝 Auditoria

As operações de criação, alteração e remoção de projetos, tarefas e usuários geram eventos de auditoria.

Características:

- Registro no schema correspondente ao tenant.
- Persistência na mesma transação da operação principal.
- Consulta restrita a administradores autorizados.
- Filtro por tipo de entidade: `PROJECT`, `TASK`, `COMMENT` e `USER`.

## ⚙️ Tecnologias utilizadas

| Tecnologia | Aplicação |
|---|---|
| Java 21 | Linguagem principal |
| Spring Boot 4 | Framework backend |
| Spring Security | Autenticação e autorização |
| Spring Data JPA | Persistência de dados |
| Hibernate | ORM e gerenciamento multi-tenant |
| PostgreSQL | Banco de dados relacional |
| Flyway | Versionamento e migrations |
| JWT | Autenticação baseada em tokens |
| HikariCP | Pool de conexões |
| Docker | Containerização |
| Docker Compose | Orquestração do ambiente |
| Spring Boot Actuator | Health checks e informações da aplicação |
| Prometheus | Exposição de métricas |
| JUnit 5 | Testes automatizados |
| Mockito | Testes unitários |
| Testcontainers | Testes de integração com PostgreSQL |

## 🚀 Como executar

### Pré-requisitos

- JDK 21
- Docker
- Docker Compose

### Executar com Docker Compose

```bash
cp .env.example .env     # preencha JWT_SECRET (mín. 32 caracteres) e a senha do admin (mín. 12)
docker compose up --build
```

O Compose não sobe sem `JWT_SECRET`, `BOOTSTRAP_ADMIN_USERNAME` e `BOOTSTRAP_ADMIN_PASSWORD`: não há segredo nem senha padrão. O Postgres só é publicado em `127.0.0.1`.

A aplicação ficará disponível em:

```text
API:        http://localhost:8080
PostgreSQL: localhost:5432
Health:     http://localhost:8080/actuator/health
Info:       http://localhost:8080/actuator/info
```

### Executar localmente

Inicie o PostgreSQL:

```bash
docker compose up db -d
```

Execute a aplicação:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

O profile `dev` (`application-dev.yml`) traz um segredo JWT e um admin `root` apenas para desenvolvimento local. Sem ele a aplicação exige `JWT_SECRET`. Nunca use `dev` em um ambiente acessível por terceiros.

No Windows:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

### Variáveis de ambiente

| Variável | Descrição |
|---|---|
| `JWT_SECRET` | **Obrigatória.** Chave de assinatura JWT (mínimo de 32 caracteres) |
| `BOOTSTRAP_ADMIN_USERNAME` | Usuário inicial do administrador da plataforma |
| `BOOTSTRAP_ADMIN_PASSWORD` | Senha inicial do administrador (mínimo de 12 caracteres) |
| `app.rate-limit.*` | `enabled`, `login-per-minute` (10), `refresh-per-minute` (30), `register-per-hour` (5), por IP |
| `app.tenants.cache-ttl` | Tempo de vida do cache de tenants |
| `app.tenants.provisioning-timeout` | Idade a partir da qual uma reserva de slug sem ativação é considerada órfã (padrão `15m`) |

## 🔌 Endpoints da API

### Autenticação

| Método | Endpoint | Descrição |
|---|---|---|
| POST | `/api/auth/register-tenant` | Cadastro de tenant e primeiro administrador |
| POST | `/api/auth/login` | Autenticação |
| POST | `/api/auth/refresh` | Renovação de tokens |
| POST | `/api/auth/logout` | Encerramento da sessão |

### Usuário e organização

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/me` | Dados do usuário autenticado |
| POST | `/api/me/password` | Alteração de senha |
| GET | `/api/tenant` | Plano e consumo do tenant |
| GET | `/api/users` | Listagem paginada de usuários |
| POST | `/api/users` | Cadastro de usuário |
| PATCH | `/api/users/{id}` | Atualização de usuário |
| DELETE | `/api/users/{id}` | Remoção de usuário |

### Projetos

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/projects` | Listagem paginada |
| POST | `/api/projects` | Criação de projeto |
| GET | `/api/projects/{id}` | Detalhes do projeto |
| PUT | `/api/projects/{id}` | Atualização de projeto |
| DELETE | `/api/projects/{id}` | Remoção de projeto e tarefas (somente administradores) |

### Tarefas

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/projects/{id}/tasks` | Listagem de tarefas do projeto (filtros e ordenação) |
| POST | `/api/projects/{id}/tasks` | Criação de tarefa |
| GET | `/api/tasks/mine` | Minhas tarefas (aceita os filtros e a ordenação) |
| GET | `/api/tasks/{id}` | Detalhes da tarefa |
| PUT | `/api/tasks/{id}` | Atualização de tarefa |
| DELETE | `/api/tasks/{id}` | Remoção de tarefa |
| PATCH | `/api/tasks/{id}/status` | Atualização de status |

### Comentários

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/tasks/{id}/comments` | Listagem paginada (mais antigo primeiro) |
| POST | `/api/tasks/{id}/comments` | Novo comentário |
| PUT | `/api/comments/{id}` | Edição (somente o autor) |
| DELETE | `/api/comments/{id}` | Remoção (autor ou administrador) |

### Administração da plataforma

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/admin/tenants` | Listagem global de tenants |
| PATCH | `/api/admin/tenants/{id}/status` | Ativação ou desativação |
| PATCH | `/api/admin/tenants/{id}/plan` | Alteração de plano |
| GET | `/api/audit` | Consulta de auditoria |

### Observabilidade

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/actuator/health` | Saúde da aplicação |
| GET | `/actuator/info` | Informações da aplicação |
| GET | `/actuator/prometheus` | Métricas Prometheus |

**Observação:** os endpoints administrativos exigem `PLATFORM_ADMIN`. Os endpoints de gerenciamento de usuários e auditoria exigem `TENANT_ADMIN`, respeitando o contexto do tenant.

## 🧪 Testes automatizados

Execute a suíte de testes:

```bash
./mvnw test
```

### Cobertura de cenários

| Teste | Cenários validados |
|---|---|
| `JwtServiceTest` | Geração e validação de JWT |
| `PlanTest` | Regras e limites dos planos |
| `TenantIsolationTest` | Isolamento entre tenants e proteção contra troca indevida de contexto |
| `BaiaApplicationTests` | RBAC e desativação de tenants |
| `ConcurrencyTest` | Cadastro simultâneo do mesmo slug e limites de plano sob concorrência |
| `RateLimitFilterTest` | Limites por IP, janela e `Retry-After` |
| `SaasFeaturesTest` | Sessões, refresh tokens, tarefas, auditoria, limites e paginação |
| `TaskCollaborationTest` | Filtros e ordenação de tarefas, ciclo e permissões de comentários, isolamento entre tenants e cascade |
| `ProvisioningReaperTest` | Remoção de reservas órfãs (schema e linha), preservação de reservas recentes e tenants ativos, reuso do slug |
| `TaskQueryHelpersTest` | Whitelist de ordenação e escape de curingas do `LIKE` (unitário) |
| `RequestIdFilterTest` | Propagação, geração e sanitização do `X-Request-ID` (unitário) |

Os testes de integração utilizam **Testcontainers**, exigindo Docker em execução.

## ⚠️ Considerações para produção

O projeto contempla algumas decisões arquiteturais importantes e também documenta pontos que exigem atenção em ambientes distribuídos:

- **Pool de conexões:** o HikariCP é compartilhado. O `search_path` precisa ser restaurado corretamente ao devolver cada conexão ao pool.
- **Cache distribuído:** o `TenantDirectory` mantém cache local por instância. Com múltiplas réplicas, a desativação de um tenant pode levar até o TTL configurado para se propagar. O cache pode ser desabilitado com `0s`.
- **Concorrência nos limites:** a contagem e a inserção ocorrem sob lock da linha do tenant (`SELECT ... FOR UPDATE`). Criações simultâneas do mesmo tenant são serializadas; tenants diferentes não se bloqueiam.
- **Cadastro de tenant:** o slug é reservado por um `INSERT` (constraint `UNIQUE`) antes de criar o schema (`provisioning=true`). Só quem reservou cria ou remove o schema. Se o processo morrer entre a reserva e a ativação, o `ProvisioningReaper` (a cada 10 minutos) remove, depois de `app.tenants.provisioning-timeout`, o schema e a linha órfãos, liberando o slug. A linha é travada com `FOR UPDATE` e reconferida na transação, então um cadastro lento nunca tem o tenant ativo apagado, e o slug só é liberado depois do schema removido.
- **Migrations:** executar migrations de todos os tenants durante o boot é adequado para ambientes menores. Em cenários com centenas de tenants, recomenda-se migrar por meio de um job.
- **Revogação de access tokens:** JWTs já emitidos continuam válidos (com o papel antigo) até expirarem. O padrão é de 15 minutos; reduza ou adicione uma verificação de versão do token se precisar de efeito imediato.
- **Renovação simultânea:** duas requisições utilizando o mesmo refresh token podem ser interpretadas como reutilização indevida. Os clientes precisam serializar as renovações.
- **Rate limiting:** login, refresh e cadastro de tenant têm limite por IP, mas em memória e por instância (com N réplicas o limite efetivo é N vezes maior). Para um limite global use Redis ou o API gateway. Atrás de proxy configure `server.forward-headers-strategy=native`, senão todos os clientes compartilham o IP do proxy.

## 🔎 Logs e correlação

Cada requisição recebe um `X-Request-ID` (o enviado pelo cliente, se tiver até 64 caracteres de `A-Za-z0-9._-`; senão um UUID), devolvido no header da resposta. As linhas de log trazem `[requestId|tenant|user]`:

```text
 INFO [3f1c...|acme|8a2b...] c.p.baia.task.TaskService : ...
```

Rotas públicas (login, cadastro) mostram tenant e usuário vazios.

## 🐳 Container e CI

- A imagem roda como usuário **não-root**, dimensiona o heap pelo limite de memória do container (`MaxRAMPercentage=75`) e tem `HEALTHCHECK` em `/actuator/health`.
- `.github/workflows/ci.yml` roda `./mvnw verify` (Java 21, Testcontainers) e valida o build da imagem Docker.

## 🎯 Objetivo do projeto

O Baia foi desenvolvido para explorar desafios reais de arquitetura backend em aplicações SaaS, indo além das operações CRUD convencionais.

O foco está em:

- Arquitetura multi-tenant e isolamento de dados.
- Segurança de autenticação e gerenciamento de sessões.
- Controle de acesso e autorização.
- Consistência transacional e auditoria.
- Gerenciamento de recursos por planos.
- Concorrência e gerenciamento de conexões.
- Testes automatizados de integração.
- Observabilidade e preparação para ambientes distribuídos.

**Baia: uma API multi-tenant construída com foco em segurança, isolamento, consistência e escalabilidade.**
