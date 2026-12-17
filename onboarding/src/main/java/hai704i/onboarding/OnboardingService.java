package hai704i.onboarding;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** The orchestrator: it knows the steps, their order and their compensations. */
@Service
public class OnboardingService {

    private static final Logger log = LoggerFactory.getLogger(OnboardingService.class);

    private final EmployeeClient employees;
    private final PayrollClient payroll;
    private final EquipmentClient equipment;

    OnboardingService(EmployeeClient employees, PayrollClient payroll, EquipmentClient equipment) {
        this.employees = employees;
        this.payroll = payroll;
        this.equipment = equipment;
    }

    public OnboardingResult onboard(NewEmployee e) {
        String id = e.matricule();
        // One new key per onboarding request
        String key = UUID.randomUUID().toString();
        employees.create(e, key);

        try {
            Retry.run(() -> payroll.open(id, e.salaireMensuel()));
        } catch (ServiceRefused | ServiceUnreachable failure) {
            compensate("close payroll account " + id, () -> payroll.close(id));
            compensate("delete employee " + id, () -> employees.delete(id));
            throw new OnboardingFailed("payroll failed: " + failure.getMessage(), Retry.isTransient(failure));
        }

        try {
            return new OnboardingResult(id, "COMPLETED", equipment.assign(id));
        } catch (ServiceRefused | ServiceUnreachable failure) {
            if (Retry.isTransient(failure)) {
                log.warn("equipment unavailable for {}: {}", id, failure.getMessage());
                return new OnboardingResult(id, "EQUIPMENT_PENDING", null);
            }
            compensate("close payroll account " + id, () -> payroll.close(id));
            compensate("delete employee " + id, () -> employees.delete(id));
            throw new OnboardingFailed("equipment refused: " + failure.getMessage(), false);
        }
    }

    /** A failing compensation must not stop the next ones. */
    private void compensate(String name, Runnable action) {
        try {
            action.run();
            log.info("compensation done: {}", name);
        } catch (RuntimeException e) {
            log.error("compensation FAILED: {}", name, e);
        }
    }
}
