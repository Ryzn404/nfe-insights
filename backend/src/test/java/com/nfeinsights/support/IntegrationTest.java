package com.nfeinsights.support;

import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base dos testes de integração: um único contexto Spring (reaproveitado entre as classes) e banco limpo antes de
 * cada teste. Roda em H2 por padrão e em PostgreSQL no CI, sem mudar nada aqui.
 */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected MockMvc mockMvc;

    @BeforeEach
    void cleanDatabase() {
        for (String table : new String[] {"import_file_result", "import_job", "invoice_item", "invoice"}) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }

    protected static byte[] fixtureBytes(String name) {
        try (InputStream in = IntegrationTest.class.getResourceAsStream("/nfe/" + name)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
