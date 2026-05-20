package com.example.contentsafety.infrastructure.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

public class InMemoryMemoryStore implements MemoryStore {

    private final LinkedList<ReviewCase> storage = new LinkedList<>();

    @Override
    public synchronized void save(ReviewCase reviewCase) {
        storage.addFirst(reviewCase);
        if (storage.size() > 1000) {
            storage.removeLast();
        }
    }

    @Override
    public synchronized List<ReviewCase> latest(int limit) {
        if (storage.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(storage.subList(0, Math.min(limit, storage.size())));
    }
}
