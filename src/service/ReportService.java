package service;

import dao.Repository;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import model.Refund;

public class ReportService {

    private final Repository<Refund> refundRepo;

    public ReportService(Repository<Refund> refundRepo) {
        this.refundRepo = refundRepo;
    }

    public String buildRefundReport(String typeFilter) {
        List<String> lines = refundRepo.findAll().stream()
                .filter(r -> typeFilter == null || typeFilter.isEmpty()
                        || r.getType().equalsIgnoreCase(typeFilter))
                .sorted(Comparator.comparingDouble(Refund::getAmount).reversed())
                .map(r -> String.format(" %s | PNR: %-10s | %-12s | Rs. %7.2f (%4.1f%%) | %s | %s",
                        r.getRefundId(), r.getPnr(), r.getType(), r.getAmount(),
                        r.getPercent(), r.getStatus(), r.getReason()))
                .collect(Collectors.toList());

        StringBuilder sb = new StringBuilder();
        sb.append("---------------- REFUND REPORT ----------------\n");
        if (lines.isEmpty()) {
            sb.append(" No refund records found.\n");
        } else {
            for (String line : lines) {
                sb.append(line).append("\n");
            }
        }
        sb.append("-----------------------------------------------");
        return sb.toString();
    }
}
