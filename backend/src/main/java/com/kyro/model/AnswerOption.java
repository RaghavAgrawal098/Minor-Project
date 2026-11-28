package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "answer_options", indexes = {
        @Index(name = "ix_answer_options_question_id", columnList = "question_id")
})
@Getter
@Setter
@NoArgsConstructor
public class AnswerOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(nullable = false, length = 500)
    private String text;

    @Column(name = "is_correct", nullable = false)
    private boolean correct = false;

    @Column(name = "order_index", nullable = false)
    private Integer orderIndex = 0;

    public AnswerOption(Question question, String text, boolean correct, Integer orderIndex) {
        this.question = question;
        this.text = text;
        this.correct = correct;
        this.orderIndex = orderIndex != null ? orderIndex : 0;
    }
}
