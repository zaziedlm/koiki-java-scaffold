package com.example.equipment.lending.adapter.inbound.web;

import com.example.equipment.lending.application.LendingFailure;
import com.example.equipment.lending.domain.model.Reservation;

/** Japanese messages for lending failures. */
final class LendingMessages {

    private LendingMessages() {
    }

    static String of(LendingFailure failure) {
        return switch (failure) {
            case NOT_FOUND -> "予約または備品が見つかりません。";
            case CONCURRENT_MODIFICATION -> "他の操作で予約が更新されました。画面を開き直してください。";
            case PERIOD_REVERSED -> "終了日は開始日以降の日付にしてください。";
            case START_IN_PAST -> "開始日は今日以降の日付にしてください。";
            case START_TOO_FAR_AHEAD -> "予約できるのは" + Reservation.MAX_DAYS_AHEAD + "日先までです。";
            case PERIOD_TOO_LONG -> "1回の予約期間は" + Reservation.MAX_DAYS + "日以内です。";
            case PURPOSE_INVALID -> "利用目的を200文字以内で入力してください。";
            case REASON_REQUIRED -> "理由を入力してください。";
            case COMMENT_TOO_LONG -> "コメントが長すぎます。";
            case INVALID_STATE -> "現在の状態ではこの操作はできません。画面を開き直してください。";
            case SELF_DECISION -> "自分の予約は承認・却下できません。別の備品担当者に依頼してください。";
            case NOT_REQUESTER -> "申請者本人だけが取り消せます。";
            case OUTSIDE_LENDING_PERIOD -> "貸出は予約期間中（開始日〜終了日）にだけ記録できます。";
            case ASSET_UNAVAILABLE -> "この備品は現在貸出できません。";
            case PERIOD_CONFLICT -> "指定した期間は、この備品の他の予約と重なっています。";
            case ASSET_ALREADY_LENT -> "この備品は他の予約で貸出中です。先に返却を記録してください。";
        };
    }
}
