package com.livepoll.domain;

/** 배경 음악을 바꿀 수 있는 장면. */
public enum MusicScene {
    /** 대기 화면 (QR 안내) */
    LOBBY,
    /** 질문 중 (진행자 화면에서 켰을 때만) */
    QUESTION
}
