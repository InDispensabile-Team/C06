package indispensabile.persistence;

import indispensabile.logic.exception.DataAccessException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fabbrica di connessioni JDBC in modalita' duale H2 / MySQL.
 *
 * <p>Chiavi di configurazione (config.properties, vedi config.properties.example):
 * {@code db.mode} (h2|mysql, default h2), {@code db.h2.url|user|password},
 * {@code db.mysql.url|user|password}, {@code db.init} (true|false; in H2 il default e' true,
 * in MySQL il default e' false). Se config.properties non esiste (ne' nel classpath ne' nella
 * directory di lavoro) si usa H2 su file locale con inizializzazione automatica.
 * Nessuna credenziale e' presente nel codice.
 *
 * <p>L'inizializzazione (schema.sql + seed.sql dal classpath) e' idempotente e thread-safe.
 * Gli URL gia' inizializzati nella JVM sono memorizzati in una cache statica, cosi' gli script
 * non vengono rieseguiti inutilmente sullo stesso URL (check-and-init sotto lock). Per i test
 * esiste {@link #resetInitializationCache()}; la riesecuzione resta sicura perche' gli script
 * usano IF NOT EXISTS / INSERT IGNORE.
 */
public class DBConnection {

    /** URL H2 in-memory consigliato per i test. */
    public static final String H2_TEST_URL =
            "jdbc:h2:mem:testdb;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";

    private static final String CONFIG_FILE = "config.properties";
    private static final String H2_OPTIONS = ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;AUTO_SERVER=TRUE";
    /** Variabile d'ambiente che sovrascrive l'URL H2 di default (non ha effetto se db.h2.url e' in config). */
    private static final String ENV_DB_URL = "DB_URL";
    private static final String DEFAULT_H2_USER = "sa";
    private static final Object INIT_LOCK = new Object();
    private static final Set<String> INITIALIZED_URLS = ConcurrentHashMap.newKeySet();

    private final String url;
    private final String user;
    private final String password;
    private final boolean initOnStart;

    /**
     * Costruisce la connessione leggendo config.properties (classpath, poi file system) con
     * fallback ai default H2.
     *
     * @pre nessuna
     * @post la configurazione e' risolta; se l'init e' abilitato, lo schema e' creato
     * @throws DataAccessException se la lettura della configurazione o l'init falliscono
     */
    public DBConnection() {
        this(loadConfig());
    }

    /**
     * Costruisce la connessione da Properties custom (stesse chiavi di config.properties).
     *
     * @pre props != null
     * @post come {@link #DBConnection()}
     * @throws IllegalArgumentException se props e' null o db.mode non valido
     * @throws DataAccessException se l'init fallisce
     */
    public DBConnection(Properties props) {
        if (props == null) {
            throw new IllegalArgumentException("props non puo' essere null");
        }
        String mode = props.getProperty("db.mode", "h2").trim().toLowerCase();
        if ("h2".equals(mode)) {
            this.url = props.getProperty("db.h2.url", defaultH2Url(System.getenv(ENV_DB_URL)));
            this.user = props.getProperty("db.h2.user", DEFAULT_H2_USER);
            this.password = props.getProperty("db.h2.password", "");
            this.initOnStart = Boolean.parseBoolean(props.getProperty("db.init", "true"));
            loadDriver("org.h2.Driver");
        } else if ("mysql".equals(mode)) {
            this.url = props.getProperty("db.mysql.url");
            this.user = props.getProperty("db.mysql.user");
            this.password = props.getProperty("db.mysql.password");
            this.initOnStart = Boolean.parseBoolean(props.getProperty("db.init", "false"));
            if (url == null || url.isBlank()) {
                throw new IllegalArgumentException("db.mysql.url mancante in modalita' mysql");
            }
            loadDriver("com.mysql.cj.jdbc.Driver");
        } else {
            throw new IllegalArgumentException("db.mode non valido: " + mode);
        }

        initializeIfNeeded();
    }

    /**
     * URL H2 di runtime: {@code DB_URL} se valorizzata, altrimenti file persistente in
     * {@code ~/.indispensabile/indispensabile} (fuori da target/, sopravvive ai riavvii di Tomcat).
     *
     * @pre nessuna
     * @post risultato non vuoto
     */
    static String defaultH2Url(String envUrl) {
        if (envUrl != null && !envUrl.isBlank()) {
            return envUrl.trim();
        }
        String home = System.getProperty("user.home", ".").replace('\\', '/');
        return "jdbc:h2:file:" + home + "/.indispensabile/indispensabile" + H2_OPTIONS;
    }

    static void loadDriver(String driverClass) {
        try {
            Class.forName(driverClass);
        } catch (ClassNotFoundException e) {
            throw new DataAccessException("Driver JDBC non trovato: " + driverClass, e);
        }
    }


    /**
     * Costruisce una connessione H2 (o altro JDBC) con URL esplicito, con init abilitato.
     *
     * @pre url non null/vuoto
     * @post schema.sql + seed.sql applicati
     * @throws IllegalArgumentException se url nullo/vuoto
     * @throws DataAccessException se l'init fallisce
     */
    public DBConnection(String url, String user, String password) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("url non puo' essere vuoto");
        }
        this.url = url;
        this.user = user;
        this.password = password == null ? "" : password;
        this.initOnStart = true;
        initializeIfNeeded();
    }

    /**
     * Factory per i test: H2 in-memory MySQL-mode su {@link #H2_TEST_URL}.
     *
     * @pre nessuna
     * @post database in-memory inizializzato
     * @throws DataAccessException se l'init fallisce
     */
    public static DBConnection forInMemoryTest() {
        return new DBConnection(H2_TEST_URL, "sa", "");
    }

    /**
     * Restituisce una nuova connessione a ogni chiamata; il chiamante deve chiuderla.
     *
     * @pre nessuna
     * @post connessione aperta con autoCommit di default
     * @throws DataAccessException se la connessione non e' ottenibile
     */
    public Connection getConnection() {
        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            throw new DataAccessException("Impossibile ottenere la connessione al database", e);
        }
    }

    private void initializeIfNeeded() {
        if (!initOnStart || INITIALIZED_URLS.contains(url)) {
            return;
        }
        synchronized (INIT_LOCK) {
            if (INITIALIZED_URLS.contains(url)) {
                return;
            }
            try (Connection c = getConnection(); Statement st = c.createStatement()) {
                for (String script : new String[] {"schema.sql", "seed.sql"}) {
                    for (String sql : splitStatements(readResource(script))) {
                        st.execute(sql);
                    }
                }
            } catch (SQLException e) {
                throw new DataAccessException("Inizializzazione del database fallita", e);
            }
            INITIALIZED_URLS.add(url);
        }
    }

    /**
     * Svuota la cache degli URL inizializzati (uso riservato ai test).
     *
     * @pre nessuna
     * @post la prossima costruzione con init abilitato riesegue schema.sql e seed.sql (idempotenti)
     */
    static void resetInitializationCache() {
        synchronized (INIT_LOCK) {
            INITIALIZED_URLS.clear();
        }
    }

    private static String readResource(String name) {
        try (InputStream in = DBConnection.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new DataAccessException("Risorsa non trovata nel classpath: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataAccessException("Lettura di " + name + " fallita", e);
        }
    }

    private static Properties loadConfig() {
        Properties props = new Properties();
        try (InputStream in = DBConnection.class.getClassLoader().getResourceAsStream(CONFIG_FILE)) {
            if (in != null) {
                props.load(in);
                return props;
            }
        } catch (IOException e) {
            throw new DataAccessException("Lettura di " + CONFIG_FILE + " fallita", e);
        }
        Path file = Path.of(CONFIG_FILE);
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                throw new DataAccessException("Lettura di " + CONFIG_FILE + " fallita", e);
            }
        }
        return props; // vuote: i default H2 vengono applicati dal costruttore
    }

    /**
     * Divide uno script SQL in statement su ';' finale, ignorando commenti ("--" e blocchi)
     * e ';' dentro literal con apici singoli/doppi o backtick.
     *
     * @pre script != null
     * @post ogni elemento e' uno statement non vuoto, senza ';' finale
     */
    static List<String> splitStatements(String script) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int n = script.length();
        char quote = 0;
        for (int i = 0; i < n; i++) {
            char ch = script.charAt(i);
            if (quote != 0) {
                cur.append(ch);
                if (ch == quote) {
                    if (i + 1 < n && script.charAt(i + 1) == quote) { // apice raddoppiato
                        cur.append(quote);
                        i++;
                    } else {
                        quote = 0;
                    }
                }
                continue;
            }
            if (ch == '\'' || ch == '"' || ch == '`') {
                quote = ch;
                cur.append(ch);
            } else if (ch == '-' && i + 1 < n && script.charAt(i + 1) == '-') {
                while (i < n && script.charAt(i) != '\n') {
                    i++;
                }
                cur.append('\n');
            } else if (ch == '/' && i + 1 < n && script.charAt(i + 1) == '*') {
                int end = script.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 1;
                cur.append(' ');
            } else if (ch == ';') {
                addIfNotBlank(out, cur);
            } else {
                cur.append(ch);
            }
        }
        addIfNotBlank(out, cur);
        return out;
    }

    private static void addIfNotBlank(List<String> out, StringBuilder cur) {
        String s = cur.toString().trim();
        if (!s.isEmpty()) {
            out.add(s);
        }
        cur.setLength(0);
    }
}
