package indispensabile.testCategoryPartition;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ExtensionContext.Store.CloseableResource;
import org.junit.jupiter.api.extension.TestWatcher;

/**
 * Estensione JUnit 5 che raccoglie gli esiti di tutti i test annotati con
 * {@link CategoryPartitionCase} e, a fine esecuzione, crea un NUOVO documento Markdown
 * con data/ora nella cartella {@code testCategoryPartition/reports} senza mai
 * sovrascrivere i report precedenti.
 */
public class CategoryPartitionReportExtension implements BeforeAllCallback, TestWatcher {

    private static final Namespace NAMESPACE = Namespace.create(CategoryPartitionReportExtension.class);
    private static final String SESSION_KEY = "CP_REPORT_SESSION";
    private static final Path REPORT_DIR = Path.of("testCategoryPartition", "reports");

    @Override
    public void beforeAll(ExtensionContext context) {
        getSession(context);
    }

    @Override
    public void testSuccessful(ExtensionContext context) {
        record(context, "PASSED", "");
    }

    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
        String msg = cause == null ? "Errore sconosciuto"
                : cause.getClass().getSimpleName() + ": " + sanitize(cause.getMessage());
        record(context, "FAILED", msg);
    }

    @Override
    public void testAborted(ExtensionContext context, Throwable cause) {
        String msg = cause == null ? "Aborted" : sanitize(cause.getMessage());
        record(context, "ABORTED", msg);
    }

    @Override
    public void testDisabled(ExtensionContext context, Optional<String> reason) {
        record(context, "DISABLED", sanitize(reason.orElse("Disabilitato")));
    }

    private void record(ExtensionContext context, String status, String details) {
        Optional<Method> methodOpt = context.getTestMethod();
        if (methodOpt.isEmpty()) {
            return;
        }
        CategoryPartitionCase meta = methodOpt.get().getAnnotation(CategoryPartitionCase.class);
        if (meta == null) {
            return;
        }
        getSession(context).add(new TestResultRow(
                meta.id(),
                meta.useCase(),
                meta.frame(),
                meta.oracle(),
                status,
                details
        ));
    }

    private ReportSession getSession(ExtensionContext context) {
        return context.getRoot().getStore(NAMESPACE)
                .getOrComputeIfAbsent(SESSION_KEY, k -> new ReportSession(), ReportSession.class);
    }

    private static String sanitize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("|", "/").replace("\r", " ").replace("\n", " ").trim();
    }

    private record TestResultRow(
            String id,
            String useCase,
            String frame,
            String oracle,
            String status,
            String details) {
    }

    /**
     * Implementa CloseableResource: JUnit 5 invoca automaticamente close() una sola volta
     * al termine dell'intera esecuzione della suite, producendo un report unico per run.
     */
    private static final class ReportSession implements CloseableResource {
        private final LocalDateTime startedAt = LocalDateTime.now();
        private final Queue<TestResultRow> results = new ConcurrentLinkedQueue<>();

        void add(TestResultRow row) {
            results.add(row);
        }

        @Override
        public void close() throws IOException {
            if (results.isEmpty()) {
                return;
            }
            Files.createDirectories(REPORT_DIR);

            List<TestResultRow> sorted = new ArrayList<>(results);
            sorted.sort(Comparator.comparing(TestResultRow::useCase).thenComparing(TestResultRow::id));

            long passed = sorted.stream().filter(r -> "PASSED".equals(r.status())).count();
            long failed = sorted.stream().filter(r -> "FAILED".equals(r.status())).count();
            long other = sorted.size() - passed - failed;

            DateTimeFormatter humanFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
            DateTimeFormatter fileFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

            StringBuilder md = new StringBuilder();
            md.append("# Report Esecuzione Test Category Partition — InDispensabile (C06)\n\n");
            md.append("- **Data e Ora Esecuzione:** ").append(startedAt.format(humanFmt)).append("\n");
            md.append("- **Totale Test Case Eseguiti:** ").append(sorted.size()).append("\n");
            md.append("- **Superati (PASSED):** ").append(passed).append("\n");
            md.append("- **Falliti (FAILED):** ").append(failed).append("\n");
            md.append("- **Altri (ABORTED/DISABLED):** ").append(other).append("\n\n");

            md.append("| Test Case ID | Use Case | Test Frame | Oracolo Atteso | Esito | Dettagli |\n");
            md.append("| :--- | :--- | :--- | :--- | :---: | :--- |\n");
            for (TestResultRow r : sorted) {
                md.append("| `").append(r.id()).append("` ")
                        .append("| ").append(sanitize(r.useCase())).append(" ")
                        .append("| `").append(sanitize(r.frame())).append("` ")
                        .append("| ").append(sanitize(r.oracle())).append(" ")
                        .append("| **").append(r.status()).append("** ")
                        .append("| ").append(sanitize(r.details())).append(" |\n");
            }

            Path target = createUniqueReportFile("CP_Report_" + startedAt.format(fileFmt));
            Files.writeString(target, md.toString(), StandardCharsets.UTF_8, StandardOpenOption.WRITE);
        }

        private Path createUniqueReportFile(String baseName) throws IOException {
            int attempt = 0;
            while (true) {
                String name = (attempt == 0) ? baseName + ".md" : baseName + "_" + attempt + ".md";
                Path candidate = REPORT_DIR.resolve(name);
                try {
                    return Files.createFile(candidate);
                } catch (FileAlreadyExistsException e) {
                    attempt++;
                }
            }
        }
    }
}
