package com.smartcare.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SqlScriptTest {

    @Test
    void splitsStatementsAndIgnoresCommentsAndQuotedSemicolons() {
        SqlScript s = SqlScript.parse("-- comment; not a statement\nCREATE DATABASE x;\nUSE x;\n"
                + "/* block; */ INSERT INTO t VALUES ('a;b', 'it''s');\n# hash comment\nSELECT 1");
        assertEquals(4, s.statements().size());
        assertEquals("INSERT INTO t VALUES ('a;b', 'it''s')", s.statements().get(2));
        List<String> app = s.applicationStatements();
        assertEquals(2, app.size(), "CREATE DATABASE and USE are skipped for the application");
    }

    @Test
    void projectSchemaScriptContainsEveryRequiredTable() throws Exception {
        SqlScript s = SqlScript.loadSchema();
        String all = String.join("\n", s.statements());
        for (String table : DatabaseInitializer.REQUIRED_TABLES) {
            assertTrue(all.contains("CREATE TABLE IF NOT EXISTS " + table + " "), table);
        }
        assertTrue(s.statements().get(0).startsWith("CREATE DATABASE IF NOT EXISTS smartcare_db"));
        assertFalse(s.applicationStatements().stream().anyMatch(x -> x.startsWith("USE ")));
        assertFalse(all.toLowerCase().contains("drop table"), "the script never drops data");
    }
}
