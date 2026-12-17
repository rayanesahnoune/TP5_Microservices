package hai704i.onboarding;

final class Retry {
    private Retry() { }

    private static final int MAX_ATTEMPTS = 3;
    private static final long[] DELAYS_MS = {500, 1000};

    static void run(Runnable action) {
        for (int attempt = 1; ; attempt++) {
            try {
                action.run();
                return;
            } catch (RuntimeException e) {
                if (!isTransient(e) || attempt == MAX_ATTEMPTS) {
                    throw e;
                }
                pause(DELAYS_MS[attempt - 1]);
            }
        }
    }

    static boolean isTransient(RuntimeException e) {
        return e instanceof ServiceUnreachable
                || (e instanceof ServiceRefused refused && refused.status() >= 500);
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("retry interrupted", interrupted);
        }
    }
}
