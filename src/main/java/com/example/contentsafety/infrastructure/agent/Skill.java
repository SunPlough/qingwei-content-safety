package com.example.contentsafety.infrastructure.agent;

public interface Skill {

    String name();

    String execute(ReviewCase reviewCase);
}
