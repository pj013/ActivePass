package com.example.app.dto;

import com.example.app.model.EventStatus;
import jakarta.validation.constraints.NotNull;

public record EventDecisionRequest(@NotNull EventStatus status) {}
