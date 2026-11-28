package indispensabile.persistence;

import indispensabile.model.Allergen;
import indispensabile.model.User;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/** Utility per i test di persistenza: DB H2 in-memory univoco (isolamento per test). */
final class H2TestSupport {

    private H2TestSupport() { }

    static String newUrl() {
        return "jdbc:h2:mem:t" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
    }

    static DBConnection freshDb() {
        return new DBConnection(newUrl(), "sa", "");
    }

    static long count(DBConnection db, String sql) {
        try (Connection c = db.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    static void exec(DBConnection db, String sql) throws SQLException {
        try (Connection c = db.getConnection(); Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    static User newUser(InDispensabileDAO dao, String email) {
        User u = new User("mario", email, "P4ssw0rd45!");
        dao.saveUser(u);
        return u;
    }

    static Allergen allergen(String name) {
        return new Allergen(name, 0);
    }
}
