# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Visão geral

API da loja Fausto Importados: Java 17, Spring Boot 3.5, Spring Security (JWT + 2FA), JPA, PostgreSQL, Flyway e Cloudinary. O front é outro repositório, em `c:\projects\typescript\fausto-importados-web`. Comentários, documentação e mensagens ao usuário são em português (várias mensagens de erro antigas estão em inglês).

## Comandos

No PowerShell use `.\mvnw.cmd` e coloque cada `-D...` entre aspas.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev   # http://localhost:8080
./mvnw test
./mvnw test -Dtest=ProductServiceTest                   # uma classe
./mvnw test -Dtest='ProductServiceTest#nomeDoMetodo'    # um teste
./mvnw clean package -DskipTests                        # o mesmo build do Dockerfile (Render)
```

A configuração vem de variáveis de ambiente, ou de um arquivo `.env` na raiz (ver `.env.example`). `TOTP_ENCRYPTION_KEY` é obrigatória para a API subir.

Produção: API no Render e banco na Neon. O `DB_URL` usa a conexão direta (sem `-pooler`). Trate push na `main` como deploy em produção: o Flyway migra o banco quando a API sobe.

## Testes e banco

- A maioria dos testes roda em H2, com o schema gerado pelas entidades (Flyway desligado).
- Migrations, constraints e concorrência precisam de PostgreSQL real (`support/TestPostgres`): Docker ligado, ou um banco descartável com `-Dtest.postgres.url=...` (`-Dtest.postgres.user`, `-Dtest.postgres.password`). Sem nenhum dos dois, esses testes são **pulados** sem falhar a suíte; confira isso antes de considerar uma migration testada.
- Mudança de schema exige migration nova em `db/migration` (SQL do PostgreSQL) e entidade compatível: em produção o Hibernate usa `ddl-auto: validate`. Não edite migrations já aplicadas.

## Arquitetura

Camadas em `com.example.fausto_importados_api`: `controller` → `services` → `repository`, com `dto` e `mapper`. Os pontos abaixo atravessam várias classes.

### Segurança
- `SecurityConfig` nega por padrão: qualquer rota não listada exige `ADMIN`. Rota pública nova precisa de `permitAll` explícito; rotas administrativas também levam `@PreAuthorize`.
- Ordem dos filtros: JWT → `RateLimitFilter` → autorização. Em `/api/admin/**`, um usuário autenticado que não é admin recebe 404.
- `@RequiresReauth` exige o header `X-Reauth` (código 2FA recente), conferido pelo `ReauthInterceptor`.
- `/auth/*` chega pelo proxy da Vercel; o IP em `X-Client-IP` só é aceito com `PROXY_SHARED_SECRET` correto.
- O CORS usa `FRONTEND_URL`. Header de resposta novo que o front precise ler entra em `setExposedHeaders`.

### Escrita no banco
- Use `Transactions.run` / `execute`: READ COMMITTED com repetição em deadlock e lock timeout. O bloco pode executar mais de uma vez, não faz chamada externa lenta (Cloudinary) e deixa a auditoria para `afterCommit`. Respeite a ordem de locks documentada na classe.
- Edições usam lock otimista (`@Version` + `Versions.check`). POSTs sensíveis passam por `IdempotencyService`.
- `REQUIRE_VERSION` e `REQUIRE_IDEMPOTENCY_KEY` estão ligadas em produção (o padrão no código é `false`). Edição nova precisa conferir a `version` e POST sensível novo precisa aceitar `Idempotency-Key`, com o front enviando o dado.

### Auditoria, erros e tempo
- Toda operação administrativa registra um `AuditAction` pelo `AuditService`; antes e depois de produtos vêm de `AuditDiff`.
- Erros passam por `GlobalExceptionHandler` (e `AuthExceptionHandler`). Para um erro com status e `code` próprios, lance `ApiProblemException`.
- Injete o bean `Clock` em regras que dependem de tempo; os testes usam `MutableClock`.

### Domínio
- Produtos têm exclusão lógica (`active`); identidade única por nome, marca e tamanho entre os ativos. `stockQuantity` e `version` só são devolvidos a administradores; a loja recebe `availableQuantity` apenas quando restam 5 unidades ou menos.
- Pedidos são criados sem login, com nomes, preços e total calculados no servidor. Pedido acima do estoque é recusado com `409 insufficient_stock` (`items` com o que resta), sem reservar: o estoque só baixa quando o admin conclui o pedido.
- O WhatsApp da loja (`StoreContactService`) só troca depois de um teste: a API gera um código, o painel o envia ao número novo e o administrador digita o que chegou.
- Upload (`/api/upload`) vai para o Cloudinary, com limite de 5 MB por arquivo (`spring.servlet.multipart`, um só para tudo). Produtos usam o campo `image`; campanhas usam `?folder=campaigns` e o campo `file`, com o tipo conferido pelo conteúdo (JPEG, PNG ou WebP; SVG recusado).

## Documentação existente

- `docs/OPERATIONS.md`: variáveis, administradores, 2FA, auditoria, backup e cuidados de implantação.
- `README.md`: autenticação, rate limiting, administradores e concorrência estão detalhados ali. As seções de estrutura do banco, produtos, pedidos, pagamentos, Swagger, curl e estrutura de pastas estão desatualizadas; confira no código.

## Correções futuras
- Regra para qualquer pessoa ou agente: bug que pode esperar a publicação em produção (achado em revisão, teste ou uso) não é corrigido na hora nem misturado à task em andamento. Registre em `docs/correcoes-futuras.md`, no repositório onde está o código com problema.
- Não esperam: segurança, perda de dados (inclusive migration que possa falhar em produção), preço, estoque ou pedido errados, quebra do que já funciona ou do contrato com o front, e o que impede o "Pronto quando" ou faz teste ou build falharem. Critérios e modelo no próprio arquivo.

## Campanhas sazonais
- Tasks em `c:\projects\typescript\fausto-importados-web\docs\campanhas-sazonais-tasks.md` (as marcadas com `API` são deste repositório). Faça uma por vez e marque `[x]` só quando atender ao "Pronto quando".
- Ativar, encerrar ou editar uma campanha nunca altera `price` ou `originalPrice` dos produtos.
- O preço promocional é calculado na hora por `CampaignPricing`, a única regra, usada na resposta pública e na criação do pedido. O pedido lê a campanha no ar direto do banco (não do cache) e recusa com `409 price_changed` quando o `expectedTotal` enviado difere do calculado.
