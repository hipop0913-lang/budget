package kr.co.pocketledger;

import java.time.LocalDate;
import java.time.LocalTime;

/* loaded from: classes.dex */
public final class Entry {
    public final String account;
    public final long amount;
    public final boolean autoDebit;
    public final String category;
    public final String counterparty;
    public final LocalDate date;
    public final long fee;
    public final long id;
    public final boolean income;
    public final String memo;
    public final String note;
    public final String photoUri;
    public final String remark;
    public final String tags;
    public final String time;
    public final String toAccount;
    public final boolean transfer;

    public Entry(long j, long j2, boolean z, String str, String str2, LocalDate localDate) {
        this(j, j2, z, str, str2, localDate, "미지정");
    }

    public Entry(long j, long j2, boolean z, String str, String str2, LocalDate localDate, String str3) {
        this(j, j2, z, str, str2, localDate, str3, "");
    }

    public Entry(long j, long j2, boolean z, String str, String str2, LocalDate localDate, String str3, String str4) {
        this(j, j2, z, str, str2, localDate, str3, str4, false, "", 0L, "", "", "");
    }

    public Entry(long j, long j2, boolean z, String str, String str2, LocalDate localDate, String str3, String str4, boolean z2, String str5, long j3, String str6, String str7, String str8) {
        this(j, j2, z, str, str2, localDate, str3, str4, z2, str5, j3, str6, str7, str8, "");
    }

    public Entry(long j, long j2, boolean z, String str, String str2, LocalDate localDate, String str3, String str4, boolean z2, String str5, long j3, String str6, String str7, String str8, String str9) {
        this(j, j2, z, str, str2, localDate, str3, str4, z2, str5, j3, str6, str7, str8, str9, false);
    }

    public Entry(long j, long j2, boolean z, String str, String str2, LocalDate localDate, String str3, String str4, boolean z2, String str5, long j3, String str6, String str7, String str8, String str9, boolean z3) {
        this(j, j2, z, str, str2, localDate, str3, str4, z2, str5, j3, str6, str7, str8, str9, z3, "");
    }

    public Entry(long j, long j2, boolean z, String str, String str2, LocalDate localDate, String str3, String str4, boolean z2, String str5, long j3, String str6, String str7, String str8, String str9, boolean z3, String str10) {
        String trim = str10 == null ? "" : str10.trim();
        this.remark = trim;
        if (trim.length() > 80) {
            throw new IllegalArgumentException("대상은 최대 80자입니다");
        }
        this.autoDebit = z3;
        String str11 = str9 == null ? "" : str9;
        this.time = str11;
        if (!str11.isEmpty()) {
            LocalTime.parse(str11);
        }
        this.transfer = z2;
        String str12 = str5 == null ? "" : str5;
        this.toAccount = str12;
        this.fee = j3;
        this.tags = str6 == null ? "" : str6;
        this.memo = str7 == null ? "" : str7;
        this.photoUri = str8 == null ? "" : str8;
        if (j3 < 0 || j3 > 999999999999L) {
            throw new IllegalArgumentException("수수료 범위를 확인하세요");
        }
        if (z2 && (z || str12.trim().isEmpty() || str12.equals(str3))) {
            throw new IllegalArgumentException("서로 다른 출금·입금 자산을 선택하세요");
        }
        if (!z2 && j3 != 0) {
            throw new IllegalArgumentException("수수료는 이체에서만 입력하세요");
        }
        String trim2 = str4 == null ? "" : str4.trim();
        this.counterparty = trim2;
        if (trim2.length() > 80) {
            throw new IllegalArgumentException("지출처·수입처는 최대 80자입니다");
        }
        if (str3 == null || str3.trim().isEmpty()) {
            throw new IllegalArgumentException("결제수단 누락");
        }
        this.account = str3;
        if (j2 <= 0 || j2 > 999999999999L) {
            throw new IllegalArgumentException("금액 범위를 확인해주세요");
        }
        if (str == null || str.trim().isEmpty() || localDate == null) {
            throw new IllegalArgumentException("필수 항목 누락");
        }
        this.id = j;
        this.amount = j2;
        this.income = z;
        this.category = str;
        this.note = str2 != null ? str2 : "";
        this.date = localDate;
    }

    public String contentDisplay() {
        return !this.note.trim().isEmpty() ? this.note : this.counterparty.isEmpty() ? this.category.split(" › ", 2)[0] : this.counterparty;
    }

    public long expenseAmount() {
        if (this.transfer) {
            return this.fee;
        }
        if (this.income) {
            return 0L;
        }
        return this.amount;
    }

    public String expenseCategory() {
        return this.transfer ? "이체 수수료" : this.category;
    }

    public String partyDisplay() {
        return this.counterparty;
    }

    public String searchable() {
        return this.note + " " + this.counterparty + " " + this.remark + " " + this.category + " " + this.account + " " + this.toAccount + " " + this.tags + " " + this.memo + " " + this.amount;
    }
}
