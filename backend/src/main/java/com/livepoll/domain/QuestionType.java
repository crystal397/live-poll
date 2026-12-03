package com.livepoll.domain;

public enum QuestionType {
    /** 단어 여러 개(최대 maxEntries)를 받아 크기로 보여준다. */
    WORD_CLOUD,
    /** 문장 하나를 받아 카드로 보여준다. */
    OPEN_ENDED,
    /** 보기 중에서 고른다 (maxEntries 개까지 복수 선택). */
    MULTIPLE_CHOICE,
    /** scaleMin ~ scaleMax 사이 숫자 하나. */
    SCALE
}
