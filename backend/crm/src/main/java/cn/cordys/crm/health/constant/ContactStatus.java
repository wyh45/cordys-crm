package cn.cordys.crm.health.constant;

public final class ContactStatus {

    public static final String CONTACTED = "CONTACTED";
    public static final String UNREACHABLE = "UNREACHABLE";
    public static final String IMPATIENT = "IMPATIENT";
    public static final String REFUSED = "REFUSED";

    private ContactStatus() {
    }

    public static String normalize(String status) {
        if (status == null || status.isBlank()) {
            return CONTACTED;
        }
        String upper = status.toUpperCase();
        switch (upper) {
            case CONTACTED:
            case UNREACHABLE:
            case IMPATIENT:
            case REFUSED:
                return upper;
            default:
                return CONTACTED;
        }
    }

    public static String label(String status) {
        switch (normalize(status)) {
            case UNREACHABLE:
                return "未接通";
            case IMPATIENT:
                return "态度不佳";
            case REFUSED:
                return "已拒绝";
            default:
                return "已联系";
        }
    }

    public static long freezeMs(String status, int followIntervalDays) {
        switch (normalize(status)) {
            case UNREACHABLE:
                return 30L * 60 * 1000;
            case IMPATIENT:
                return 14L * 24 * 60 * 60 * 1000;
            case REFUSED:
                return 365L * 24 * 60 * 60 * 1000;
            default:
                return (long) followIntervalDays * 24 * 60 * 60 * 1000;
        }
    }
}
