package io.github.cellul4r.max_flow_racer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.session.FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.context.ActiveProfiles;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/** Spring Session keeps the logins in our own tables (V9). A login belongs to an account's ID, not to its email. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginSessionTablesTest extends PostgresContainerTest {

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> logins;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aSavedLoginIsFoundByItsIdAndByItsAccount() {
        String login = saveLogin(logins, "920001");
        saveLogin(logins, "920002");

        assertEquals("920001", logins.findById(login).getAttribute(PRINCIPAL_NAME_INDEX_NAME));
        assertEquals(Set.of(login), logins.findByPrincipalName("920001").keySet());
    }

    @Test
    void deletingALoginDeletesWhatItRemembers() {
        String login = saveLogin(logins, "920003");
        String row = jdbc.queryForObject(
                "SELECT primary_id FROM spring_session WHERE session_id = ?", String.class, login);
        assertEquals(1, rememberedBy(row));

        logins.deleteById(login);

        assertNull(logins.findById(login));
        assertEquals(0, rememberedBy(row));
    }

    private static <S extends Session> String saveLogin(FindByIndexNameSessionRepository<S> logins, String accountId) {
        S login = logins.createSession();
        login.setAttribute(PRINCIPAL_NAME_INDEX_NAME, accountId);
        logins.save(login);
        return login.getId();
    }

    private int rememberedBy(String row) {
        return jdbc.queryForObject("SELECT count(*) FROM spring_session_attributes WHERE session_primary_id = ?",
                Integer.class, row);
    }
}
