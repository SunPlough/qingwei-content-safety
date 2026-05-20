package com.example.contentsafety.controller.dto;

import jakarta.validation.constraints.NotBlank;

public record DictionaryMutationRequest(@NotBlank String word) {
}
