package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.moveFlashToRequest;
import static indispensabile.presentation.ServletSupport.safeForward;
import static indispensabile.presentation.ServletSupport.safeRedirect;
import static indispensabile.presentation.ServletSupport.sessionUserId;

import indispensabile.logic.EconomicControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Balance;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Servlet /economic (UC_GEC_*). Legge sempre lo user_id dalla sessione HTTP e delega a
 * {@link EconomicControl}. GET: dashboard (attributi balance, monthlyAverage, chartLabels, chartTotals,
 * chartJson) oppure, con {@code format=json}, solo il JSON per Chart.js. Filtro {@code filter=lastMonth}
 * (SC_GEC_12). POST {@code action=addExpense}: spesa manuale (RF_GEC_02).
 */
@WebServlet("/economic")
public class EconomicServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(EconomicServlet.class.getName());

    static final String VIEW = "/WEB-INF/views/economic.jsp";
    static final String ATTR_FLASH_SUCCESS = "economicSuccess";
    static final String ATTR_FLASH_ERROR = "economicError";
    static final String DB_ERROR_MESSAGE = "Errore di accesso ai dati economici: riprovare";
    static final String FILTER_LAST_MONTH = "lastMonth";

    private static final DateTimeFormatter LABEL_FORMAT =
            DateTimeFormatter.ofPattern("MMM yyyy", Locale.ITALIAN);

    private transient EconomicControl control;

    /** Costruttore di produzione: wiring lazy in init(). */
    public EconomicServlet() {
        // inizializzazione lazy in init()
    }

    /**
     * Costruttore per iniezione (test).
     *
     * @pre control != null
     */
    EconomicServlet(EconomicControl control) {
        this.control = control;
    }

    @Override
    public void init() throws ServletException {
        if (control == null) {
            control = ServletSupport.fromContext(this, AppContextListener.ATTR_ECONOMIC_CONTROL,
                    EconomicControl.class);
        }
        if (control == null) {
            control = new EconomicControl(new InDispensabileDAO(), Clock.systemDefaultZone());
        }
    }

    /**
     * Mostra la dashboard economica o il JSON del grafico.
     *
     * @pre sessione autenticata con attributo userId
     * @post forward alla view (o JSON se format=json); errori in attributo economicError
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        boolean json = "json".equals(req.getParameter("format"));
        boolean lastMonth = FILTER_LAST_MONTH.equals(req.getParameter("filter"));
        try {
            Map<YearMonth, Double> totals = control.getMonthlyTotals(userId, lastMonth);
            String chartJson = toChartJson(totals);
            if (json) {
                writeJson(resp, HttpServletResponse.SC_OK, chartJson);
                return;
            }
            Balance balance = control.getBalance(userId);
            req.setAttribute("balance", balance);
            req.setAttribute("monthlyAverage", control.calculateMonthlyAverage(userId));
            req.setAttribute("chartLabels", totals.keySet().stream().map(EconomicServlet::label).toList());
            req.setAttribute("chartTotals", totals.values().stream().toList());
            req.setAttribute("chartJson", chartJson);
            req.setAttribute("filter", lastMonth ? FILTER_LAST_MONTH : "all");
        } catch (DataAccessException e) {
            if (json) {
                writeJson(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, errorJson(DB_ERROR_MESSAGE));
                return;
            }
            req.setAttribute(ATTR_FLASH_ERROR, DB_ERROR_MESSAGE);
        } catch (ValidationException e) {
            if (json) {
                writeJson(resp, HttpServletResponse.SC_BAD_REQUEST, errorJson(e.getMessage()));
                return;
            }
            req.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        }
        moveFlashToRequest(req, ATTR_FLASH_SUCCESS, ATTR_FLASH_ERROR);
        safeForward(req, resp, VIEW);
    }

    /**
     * Registra una spesa manuale (action=addExpense) e redirect (PRG) a /economic.
     *
     * @pre sessione autenticata con attributo userId
     * @post spesa registrata o messaggio di errore in sessione; redirect a /economic
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        HttpSession session = req.getSession(false);
        try {
            if ("addExpense".equals(req.getParameter("action"))) {
                double amount = ServletSupport.parseDouble(req.getParameter("amount"),
                        EconomicControl.INVALID_DATA_MESSAGE);
                control.recordExpense(userId, amount, null);
                session.setAttribute(ATTR_FLASH_SUCCESS, "Spesa registrata");
            } else {
                session.setAttribute(ATTR_FLASH_ERROR, "Azione non valida");
            }
        } catch (ValidationException e) {
            session.setAttribute(ATTR_FLASH_ERROR, e.getMessage());
        } catch (DataAccessException e) {
            session.setAttribute(ATTR_FLASH_ERROR, DB_ERROR_MESSAGE);
        }
        safeRedirect(resp, req.getContextPath() + "/economic");
    }

    private static String label(YearMonth m) {
        return m.format(LABEL_FORMAT);
    }

    /** JSON {"labels":[...],"totals":[...]} per il grafico a colonne Chart.js. */
    static String toChartJson(Map<YearMonth, Double> totals) {
        StringBuilder labels = new StringBuilder();
        StringBuilder values = new StringBuilder();
        for (Map.Entry<YearMonth, Double> e : totals.entrySet()) {
            if (labels.length() > 0) {
                labels.append(',');
                values.append(',');
            }
            labels.append('"').append(label(e.getKey())).append('"');
            values.append(String.format(Locale.ROOT, "%.2f", e.getValue()));
        }
        return "{\"labels\":[" + labels + "],\"totals\":[" + values + "]}";
    }

    private static String errorJson(String message) {
        return "{\"error\":\"" + message.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
    }

    private static void writeJson(HttpServletResponse resp, int status, String body) {
        try {
            resp.setStatus(status);
            resp.setContentType("application/json");
            resp.setCharacterEncoding("UTF-8");
            PrintWriter w = resp.getWriter();
            w.write(body);
            w.flush();
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Scrittura JSON fallita: {0}", e.getClass().getSimpleName());
            if (!resp.isCommitted()) {
                resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
        }
    }
}
