package com.example.my_web_app.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.my_web_app.model.TrialCategory;
import com.example.my_web_app.model.TrialSubmissionForm;
import com.example.my_web_app.repository.TrialRepository;

@Service
public class TrialSubmissionService {

	private static final int MIN_TITLE_LENGTH = 1;
	private static final int MAX_TITLE_LENGTH = 100;
	private static final int MIN_SITUATION_LENGTH = 1;
	private static final int MAX_SITUATION_LENGTH = 1000;
	private static final int MIN_CLAIM_LENGTH = 1;
	private static final int MAX_CLAIM_LENGTH = 500;

	public static final String CATEGORY_REQUIRED_MESSAGE = "カテゴリを選んでください";

	private final TrialRepository trialRepository;

	public TrialSubmissionService(TrialRepository trialRepository) {
		this.trialRepository = trialRepository;
	}

	@Transactional
	public long submitTrial(long authorId, TrialSubmissionForm form) {
		if (authorId <= 0) {
			throw new IllegalArgumentException("ログインが必要です。");
		}
		if (form == null) {
			throw new IllegalArgumentException("投稿内容を入力してください。");
		}

		String title = normalizeAndValidate(
				form.getTitle(), "タイトル", MIN_TITLE_LENGTH, MAX_TITLE_LENGTH);
		String situation = normalizeAndValidate(
				form.getSituation(), "状況説明", MIN_SITUATION_LENGTH, MAX_SITUATION_LENGTH);
		String claimA = normalizeAndValidate(
				form.getClaimA(), "A側の主張", MIN_CLAIM_LENGTH, MAX_CLAIM_LENGTH);
		String claimB = normalizeAndValidate(
				form.getClaimB(), "B側の主張", MIN_CLAIM_LENGTH, MAX_CLAIM_LENGTH);

		TrialCategory category = TrialCategory.fromCode(form.getCategory())
				.orElseThrow(() -> new IllegalArgumentException(CATEGORY_REQUIRED_MESSAGE));

		return trialRepository.saveTrial(
				authorId, title, situation, claimA, claimB, category, form.isAllowComments());
	}

	private String normalizeAndValidate(String value, String fieldName, int minimum, int maximum) {
		if (value == null) {
			throw invalidFieldException(fieldName, minimum, maximum);
		}

		String normalizedValue = value.strip();
		int codePointCount = Character.codePointCount(normalizedValue, 0, normalizedValue.length());
		if (codePointCount < minimum || codePointCount > maximum) {
			throw invalidFieldException(fieldName, minimum, maximum);
		}
		return normalizedValue;
	}

	private IllegalArgumentException invalidFieldException(String fieldName, int minimum, int maximum) {
		return new IllegalArgumentException(
				fieldName + "は" + minimum + "〜" + maximum + "文字で入力してください。");
	}
}
