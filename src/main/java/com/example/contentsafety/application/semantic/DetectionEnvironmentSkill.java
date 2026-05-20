package com.example.contentsafety.application.semantic;

import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.model.EnvironmentSignal;
import com.example.contentsafety.domain.model.RuleHit;

import java.util.List;

public interface DetectionEnvironmentSkill {

    String name();

    List<EnvironmentSignal> detect(ModerationRequest request, List<RuleHit> hits);
}
