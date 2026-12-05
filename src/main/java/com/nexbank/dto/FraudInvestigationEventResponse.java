
package com.nexbank.dto;

import com.nexbank.entity.FraudInvestigationEvent;
import com.nexbank.entity.FraudInvestigationAction;

import java.time.LocalDateTime;

public record FraudInvestigationEventResponse(

        Long eventId,

        Long alertId,

        Long investigatorId,

        String investigatorName,

        String investigatorEmail,

        FraudInvestigationAction action,

        String notes,

        LocalDateTime occurredAt

) {

    public static FraudInvestigationEventResponse from(
            FraudInvestigationEvent event
    ) {

        return new FraudInvestigationEventResponse(
                event.getId(),
                event.getFraudAlert().getId(),
                event.getInvestigator().getId(),
                event.getInvestigator().getName(),
                event.getInvestigator().getEmail(),
                event.getAction(),
                event.getNotes(),
                event.getOccurredAt()
        );
    }
}
