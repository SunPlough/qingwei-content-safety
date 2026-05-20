package com.example.contentsafety.infrastructure.agent;

import java.util.List;

public interface MemoryStore {

    void save(ReviewCase reviewCase);

    List<ReviewCase> latest(int limit);
}
