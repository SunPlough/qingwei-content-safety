package com.example.contentsafety.application.semantic;

import com.example.contentsafety.domain.model.EnvironmentMemoryEntry;

import java.util.List;

public interface EnvironmentMemoryStore {

    void remember(EnvironmentMemoryEntry entry);

    List<EnvironmentMemoryEntry> latest(String memoryKey, int limit);
}
