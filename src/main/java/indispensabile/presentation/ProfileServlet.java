package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.moveFlashToRequest;
import static indispensabile.presentation.ServletSupport.safeForward;
import static indispensabile.presentation.ServletSupport.safeRedirect;
import static indispensabile.presentation.ServletSupport.sessionUserId;

import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.User;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Arrays;
import java.util.List;

/**
 * Servlet /profile (UC_GPR_*). Lo userId proviene solo dalla sessione.
 * Azioni POST: updateDiet (param dietPreference), setExclusions (param allergens[], temporaryExclusions),
 * completeOnboarding (nessun parametro; AJAX -> 204 senza redirect, altrimenti redirect PRG a /profile).
 */
@WebServlet("/profile")
public class ProfileServlet extends AuthServletBase {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/profile.jsp";
    static final String PROFILE_PATH = "/profile";
    static final String MSG_DIET_UPDATED = "Stile alimentare aggiornato";
    static final String MSG_EXCLUSIONS_UPDATED = "Allergeni ed esclusioni aggiornati";
    static final String ATTR_ONBOARDING_COMPLETED = "onboardingCompleted";
    static final String MSG_INVALID_ACTION = "Azione non valida";

    /** Costruttore di produzione: wiring lazy in init(). */
    public ProfileServlet() {
        super();
    }

    /** Costruttore per iniezione (test). @pre control != null */
    ProfileServlet(AuthProfileControl control) {
        super(control);
    }

    /**
     * @pre sessione autenticata
     * @post forward alla view con attributi allergens, dietStyles (da diets.json), currentDiet (String, puo'
     *       essere null se non impostata) e temporaryExclusions (String, mai null)
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        moveFlashToRequest(req, ATTR_ERROR, ATTR_SUCCESS);
        try {
            req.setAttribute("allergens", control.getUserAllergens(userId));
            req.setAttribute("dietStyles", control.getDietStyleCodes());
            User profile = control.getDietaryProfile(userId);
            req.setAttribute("currentDiet", profile.getDietPreference());
            String exclusions = profile.getTemporaryExclusions();
            req.setAttribute("temporaryExclusions", exclusions == null ? "" : exclusions);
        } catch (ValidationException | AuthenticationException e) {
            req.setAttribute(ATTR_ERROR, e.getMessage());
        } catch (DataAccessException e) {
            req.setAttribute(ATTR_ERROR, DB_ERROR_MESSAGE);
        }
        safeForward(req, resp, VIEW);
    }

    /**
     * @pre sessione autenticata
     * @post azione eseguita o errore in sessione (flash); redirect (PRG) a /profile
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        Integer userId = sessionUserId(req);
        if (userId == null) {
            safeRedirect(resp, req.getContextPath() + AuthFilter.LOGIN_PATH);
            return;
        }
        HttpSession session = req.getSession(false);
        String action = req.getParameter("action");
        try {
            if ("updateDiet".equals(action)) {
                handleUpdateDiet(req, session, userId);
            } else if ("setExclusions".equals(action)) {
                handleSetExclusions(req, session, userId);
            } else if ("completeOnboarding".equals(action)) {
                handleCompleteOnboarding(req, resp, session, userId);
                return;
            } else {
                session.setAttribute(ATTR_ERROR, MSG_INVALID_ACTION);
            }
        } catch (ValidationException | AuthenticationException e) {
            session.setAttribute(ATTR_ERROR, e.getMessage());
        } catch (DataAccessException e) {
            session.setAttribute(ATTR_ERROR, DB_ERROR_MESSAGE);
        }
        safeRedirect(resp, req.getContextPath() + PROFILE_PATH);
    }

    private void handleCompleteOnboarding(HttpServletRequest req, HttpServletResponse resp, HttpSession session,
                                          int userId) {
        boolean ajax = AuthFilter.isAjaxRequest(req.getHeader("X-Requested-With"), req.getHeader("Accept"));
        try {
            control.completeOnboarding(userId);
            session.setAttribute(ATTR_ONBOARDING_COMPLETED, Boolean.TRUE);
        } catch (ValidationException | AuthenticationException e) {
            session.setAttribute(ATTR_ERROR, e.getMessage());
            failOnboarding(req, resp, ajax, HttpServletResponse.SC_BAD_REQUEST);
            return;
        } catch (DataAccessException e) {
            session.setAttribute(ATTR_ERROR, DB_ERROR_MESSAGE);
            failOnboarding(req, resp, ajax, HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return;
        }
        if (ajax) {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        } else {
            safeRedirect(resp, req.getContextPath() + PROFILE_PATH);
        }
    }

    private static void failOnboarding(HttpServletRequest req, HttpServletResponse resp, boolean ajax, int status) {
        if (ajax) {
            resp.setStatus(status);
        } else {
            safeRedirect(resp, req.getContextPath() + PROFILE_PATH);
        }
    }

    private void handleUpdateDiet(HttpServletRequest req, HttpSession session, int userId) {
        control.updateDietPreference(userId, req.getParameter("dietPreference"));
        session.setAttribute(ATTR_SUCCESS, MSG_DIET_UPDATED);
    }

    private void handleSetExclusions(HttpServletRequest req, HttpSession session, int userId) {
        String[] values = req.getParameterValues("allergens");
        List<String> allergens = values == null ? List.of() : Arrays.asList(values);
        String temporary = req.getParameter("temporaryExclusions");
        control.setExclusions(userId, allergens, temporary == null ? "" : temporary);
        session.setAttribute(ATTR_SUCCESS, MSG_EXCLUSIONS_UPDATED);
    }
}
