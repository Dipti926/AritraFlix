package kotlin.coroutines.jvm.internal;

/**
 * Forward-compatibility shim for Cloudstream3 `.cs3` plugins compiled with Kotlin 2.2+
 * (which emit calls to SpillingKt.nullOutSpilledVariable) while the host app uses kotlin-stdlib 2.0.21.
 */
public final class SpillingKt {
    private SpillingKt() {}

    public static Object nullOutSpilledVariable(Object value) {
        return null;
    }
}
