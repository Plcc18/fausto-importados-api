package com.example.fausto_importados_api;

import com.example.fausto_importados_api.support.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O caminho da publicação: um banco como o de produção antes das campanhas (V9), com catálogo, usuários e pedidos,
 * levado de uma vez até a última migration. Também a V11 sobre campanhas que já existam. Cada teste usa um schema
 * próprio, apagado no fim.
 *
 * <p>De onde vem o banco: ver {@link TestPostgres}. Sem Docker e sem banco externo, é pulado.
 */
class CampaignUpgradeMigrationTest {

    private String schema;
    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeAll
    static void startDatabase() {
        TestPostgres.startOrSkip();
    }

    @BeforeEach
    void newSchema() {
        schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        dataSource = new SingleConnectionDataSource();
        dataSource.setUrl(TestPostgres.url());
        dataSource.setUsername(TestPostgres.username());
        dataSource.setPassword(TestPostgres.password());
        Properties properties = new Properties();
        properties.setProperty("currentSchema", schema);
        dataSource.setConnectionProperties(properties);
        dataSource.setSuppressClose(true);
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void dropSchema() {
        jdbc.execute("drop schema if exists " + schema + " cascade");
        dataSource.destroy();
    }

    @Test
    void aStoreWithDataIsUpgradedWithoutChangingIt() {
        flyway("9").migrate();
        insertStoreData();
        Map<String, List<Map<String, Object>>> before = everyRow();

        flyway(null).migrate();

        assertThat(appliedVersions()).containsSubsequence("9", "10", "11", "12");
        Map<String, List<Map<String, Object>>> after = everyRow();
        // a única coluna nova numa tabela que já existia (V14): nenhum produto vira body splash sozinho
        before.get("products").forEach(row -> row.put("body_splash", false));
        // as tabelas novas nascem vazias; as que já existiam continuam iguais, linha por linha e coluna por coluna
        before.forEach((table, rows) -> assertThat(after.get(table)).as(table).isEqualTo(rows));
        assertThat(after.keySet()).contains("campaigns", "campaign_collections", "campaign_collection_products");
        assertThat(after.get("campaigns")).isEmpty();
        assertThat(overlapConstraints()).isEqualTo(1);
    }

    @Test
    void upgradingAgainDoesNothing_andTheScriptsStillMatchTheDatabase() {
        flyway(null).migrate();

        assertThat(flyway(null).migrate().migrationsExecuted).isZero();
        flyway(null).validate(); // lança se um script já aplicado tiver sido editado
    }

    @Test
    void theOverlapRuleAcceptsTheCampaignsThatDoNotConflict() {
        flyway("10").migrate();
        insertCampaign("PUBLISHED", 5, "2026-11-27T03:00:00Z", "2026-12-01T03:00:00Z");
        insertCampaign("PUBLISHED", 5, "2026-12-01T03:00:00Z", "2026-12-05T03:00:00Z"); // começa no fim da outra
        insertCampaign("PUBLISHED", 6, "2026-11-28T03:00:00Z", "2026-11-30T03:00:00Z"); // outra prioridade
        insertCampaign("DRAFT", 5, "2026-11-28T03:00:00Z", "2026-11-30T03:00:00Z");
        insertCampaign("DISABLED", 5, "2026-11-28T03:00:00Z", "2026-11-30T03:00:00Z");
        List<Map<String, Object>> before = rows("campaigns");

        flyway(null).migrate();

        assertThat(rows("campaigns")).isEqualTo(before);
        assertThat(overlapConstraints()).isEqualTo(1);
    }

    // ───────────────────────────── helpers ─────────────────────────────

    private Flyway flyway(String target) {
        var configuration = Flyway.configure()
                .dataSource(TestPostgres.url(), TestPostgres.username(), TestPostgres.password())
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration");
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    private List<String> appliedVersions() {
        return jdbc.queryForList(
                "select version from flyway_schema_history where success and version is not null order by installed_rank",
                String.class);
    }

    private int overlapConstraints() {
        return jdbc.queryForObject("""
                select count(*) from pg_constraint c join pg_namespace n on n.oid = c.connamespace
                 where c.conname = 'excl_campaigns_overlap' and n.nspname = ?
                """, Integer.class, schema);
    }

    /** Todas as linhas de todas as tabelas do schema, menos o histórico do Flyway. */
    private Map<String, List<Map<String, Object>>> everyRow() {
        Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();
        jdbc.queryForList("""
                        select table_name from information_schema.tables
                         where table_schema = ? and table_name <> 'flyway_schema_history' order by table_name
                        """, String.class, schema)
                .forEach(table -> tables.put(table, rows(table)));
        return tables;
    }

    /** {@code table} vem do próprio banco ou deste teste. */
    private List<Map<String, Object>> rows(String table) {
        return jdbc.queryForList("select * from " + table + " t order by t::text");
    }

    private void insertStoreData() {
        UUID product = UUID.randomUUID();
        UUID order = UUID.randomUUID();
        jdbc.update("""
                insert into products (id, name, brand, description, olfactive_family, category, size, price,
                                      original_price, image, in_stock, stock_quantity)
                values (?, 'Perfume', 'Marca', 'Descricao', 'floral', 'UNISSEX', '100ml', 199.90, 249.90,
                        'https://example.com/p.webp', true, 3)
                """, product);
        // fora da regra de preço da T35: a atualização não pode falhar nem mexer nele
        jdbc.update("""
                insert into products (id, name, brand, description, olfactive_family, category, size, price,
                                      original_price, image, in_stock, stock_quantity, active)
                values (?, 'Antigo', 'Marca', 'Descricao', 'citrico', 'MASCULINO', '50ml', 99.90, 89.90,
                        'https://example.com/a.webp', false, 0, false)
                """, UUID.randomUUID());
        jdbc.update("insert into users (id, email, password, role) values (?, 'admin@test.com', 'hash', 'ADMIN')",
                UUID.randomUUID());
        jdbc.update("""
                insert into orders (id, customer_name, customer_whatsapp, payment_method, total, status)
                values (?, 'Cliente', '85999999999', 'pix', 399.80, 'COMPLETED')
                """, order);
        jdbc.update("""
                insert into order_items (order_id, product_id, product_name, product_size, quantity, unit_price)
                values (?, ?, 'Perfume', '100ml', 2, 199.90)
                """, order, product);
    }

    private void insertCampaign(String status, int priority, String start, String end) {
        jdbc.update("""
                insert into campaigns (id, name, type, status, priority, starts_at, ends_at, theme,
                                       created_at, updated_at, created_by, updated_by)
                values (?, 'Campanha', 'CUSTOM', ?, ?, ?::timestamptz, ?::timestamptz, '{"dark": {}}'::jsonb,
                        now(), now(), 'admin@test.com', 'admin@test.com')
                """, UUID.randomUUID(), status, priority, start, end);
    }
}
