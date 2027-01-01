package shop.collector.moderation.screening;

import java.util.List;

public record ScreeningResult(Verdict verdict, List<ReasonCode> reasons) {

    public ScreeningResult {
        reasons = List.copyOf(reasons);
    }
}
