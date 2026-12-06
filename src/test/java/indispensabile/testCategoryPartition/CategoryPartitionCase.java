package indispensabile.testCategoryPartition;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Mappa 1:1 un metodo JUnit 5 ad un Test Case ufficiale della TCS (C06_TCS).
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface CategoryPartitionCase {
    /** Codice univoco del Test Case (es. "TC_GIA_GPA_01"). */
    String id();

    /** Use Case di riferimento (es. "UC_GIA_01 - Generazione Piano Alimentare"). */
    String useCase();

    /** Test frame Category Partition (es. "IU2, SA2, DB2, AI2, AL2"). */
    String frame();

    /** Oracolo atteso come definito nella TCS. */
    String oracle();
}
