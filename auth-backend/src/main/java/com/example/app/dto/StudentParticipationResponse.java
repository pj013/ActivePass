package com.example.app.dto;

import java.math.BigDecimal;
import java.util.List;

public record StudentParticipationResponse(List<ParticipationReportRow> records, BigDecimal totalCredits) {}
