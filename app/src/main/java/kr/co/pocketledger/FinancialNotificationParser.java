package kr.co.pocketledger;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
final class FinancialNotificationParser {
    private static final Pattern MONEY = Pattern.compile("(?<![\\d,./-])(\\d{1,3}(?:,\\d{3})+|\\d+)\\s*(?:원|KRW)(?![A-Za-z])|₩\\s*(\\d{1,3}(?:,\\d{3})+|\\d+)(?![\\d,])", 2);
    private static final Pattern NEGATIVE_FIELD = Pattern.compile("(?:잔액|누적(?:금액|이용액)?|누계|한도|포인트|적립|혜택|결제예정(?:금액)?|청구예정(?:금액)?)\\s*[:：]?\\s*$");
    private static final Pattern ACTION = Pattern.compile("입금|출금|결제|승인|사용|취소|환불|송금|이체|금액");
    private static final Pattern PARTY = Pattern.compile("(?:^|[\\s|])(?:이용\\s*가맹점(?:명)?|가맹점(?:명)?|지출처|사용처|이용처|매장|거래처|입금자(?:명)?|보낸\\s*분|송금인|의뢰인|받는\\s*분|수취인|출금처|적요)\\s*[:：]?\\s*([^\\n|]+)");
    private static final Pattern FULL_DATE = Pattern.compile("(?<!\\d)(20\\d{2})[./-](\\d{1,2})[./-](\\d{1,2})(?!\\d)");
    private static final Pattern SHORT_DATE = Pattern.compile("(?<![\\d./-])(\\d{1,2})(?:[./-]|월\\s*)(\\d{1,2})(?:일)?(?![\\d./-])");
    private static final Pattern TIME = Pattern.compile("(?<![\\d:])(?:(오전|오후|AM|PM)\\s*)?([01]?\\d|2[0-3]):([0-5]\\d)(?::[0-5]\\d)?(?:\\s*(AM|PM))?(?![\\d:])", 2);

    static final class Result {
        final long amount;
        final String date;
        final boolean dateFromText;
        final String kind;
        final String party;
        final String time;

        Result(String str, long j, String str2, String str3, String str4, boolean z) {
            this.kind = str;
            this.amount = j;
            this.party = str2;
            this.date = str3;
            this.time = str4;
            this.dateFromText = z;
        }
    }

    FinancialNotificationParser() {
    }

    static long amount(String str) {
        Matcher matcher = MONEY.matcher(str);
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        int i = -1;
        while (true) {
            if (!matcher.find()) {
                break;
            }
            String substring = str.substring(Math.max(Math.max(str.lastIndexOf(10, matcher.start()), str.lastIndexOf(124, matcher.start())) + 1, matcher.start() - 32), matcher.start());
            if (!NEGATIVE_FIELD.matcher(substring).find() && !substring.matches("(?s).*(?:[억만천조]|[-−])\\s*$")) {
                try {
                    long parseLong = Long.parseLong((matcher.group(1) != null ? matcher.group(1) : matcher.group(2)).replace(",", ""));
                    if (parseLong > 0 && parseLong <= 999999999999L) {
                        int i2 = ACTION.matcher(substring).find() ? 3 : 1;
                        if (str.substring(matcher.end(), Math.min(str.length(), matcher.end() + 10)).matches("(?s)^\\s*(입금|출금|승인|결제|취소).*$")) {
                            i2 = Math.max(i2, 3);
                        }
                        if (i2 > i) {
                            linkedHashSet.clear();
                            i = i2;
                        }
                        if (i2 == i) {
                            linkedHashSet.add(Long.valueOf(parseLong));
                        }
                    }
                } catch (NumberFormatException unused) {
                }
            }
        }
        if (linkedHashSet.size() == 1) {
            return ((Long) linkedHashSet.iterator().next()).longValue();
        }
        return 0L;
    }

    private static String cleanParty(String str) {
        String trim = str.split("\\s+(?:잔액|금액|거래일시|거래시간|누적|누계|계좌|카드번호|일시불|할부)\\s*[:：]?", 2)[0].trim();
        int length = trim.length();
        Pattern[] patternArr = {MONEY, FULL_DATE, SHORT_DATE, TIME};
        for (int i = 0; i < 4; i++) {
            Matcher matcher = patternArr[i].matcher(trim);
            if (matcher.find()) {
                length = Math.min(length, matcher.start());
            }
        }
        String trim2 = trim.substring(0, length).trim();
        return (trim2.isEmpty() || trim2.matches("(?s).*[\\r\\n].*") || trim2.matches("[:：\\s]+")) ? "" : trim2.substring(0, Math.min(80, trim2.length()));
    }

    private static String clock(String str) {
        Matcher matcher = TIME.matcher(str);
        if (!matcher.find()) {
            return "";
        }
        int parseInt = Integer.parseInt(matcher.group(2));
        String group = matcher.group(1) != null ? matcher.group(1) : matcher.group(4);
        if (group != null) {
            if (parseInt >= 1) {
                int i = 12;
                if (parseInt <= 12) {
                    int i2 = parseInt % 12;
                    if (!group.equals("오후") && !group.equalsIgnoreCase("PM")) {
                        i = 0;
                    }
                    parseInt = i2 + i;
                }
            }
            return "";
        }
        return String.format(Locale.US, "%02d:%02d", Integer.valueOf(parseInt), Integer.valueOf(Integer.parseInt(matcher.group(3))));
    }

    static Result parse(String str, String str2, long j, ZoneId zoneId) {
        return parse(str, str2, j, zoneId, true);
    }

    private static Result parse(String str, String str2, long j, ZoneId zoneId, boolean z) {
        boolean z2;
        String str3 = str == null ? "" : str;
        String str4 = str2 == null ? "" : str2;
        String str5 = str3 + "\n" + str4;
        if (str5.matches("(?is).*(인증번호|인증\\s*코드|일회용\\s*비밀번호|\\bOTP\\b|로그인|거절|미승인|승인\\s*거절|결제\\s*거절|잔액\\s*부족|결제\\s*실패|이체\\s*실패|승인\\s*불가|결제\\s*불가).*")) {
            return null;
        }
        if (z && !ACTION.matcher(str5).find()) {
            return null;
        }
        String replace = (Pattern.compile("입금(?!자|계좌|통장)|출금(?!처|계좌|통장)|결제|승인|사용|취소|환불|송금|이체").matcher(str4.replace("입출금", "")).find() ? str4 : str5).replace("입출금", "");
        boolean find = Pattern.compile("입금(?!자|계좌|통장)").matcher(replace).find();
        boolean find2 = Pattern.compile("출금(?!처|계좌|통장)").matcher(replace).find();
        String str6 = replace.matches("(?s).*(취소|환불).*") ? "cancel" : replace.matches("(?s).*(카드\\s*(대금|값)|신용카드\\s*결제대금).*") ? "card_bill" : (!replace.matches("(?s).*(이체|송금).*") || (replace.contains("자동이체") && find2)) ? (!find || find2) ? ((!find2 || find) && (find || !replace.matches("(?s).*(승인|결제|사용).*"))) ? "unknown" : "expense" : "income" : "transfer";
        if (replace.matches("(?s).*(입금|출금|결제|이체|송금)\\s*(예정|예고).*")) {
            str6 = "unknown";
        }
        long amount = amount(replace);
        String str7 = (amount != 0 || str6.equals("cancel") || str6.equals("card_bill") || str6.equals("transfer")) ? str6 : "unknown";
        LocalDate localDate = Instant.ofEpochMilli(j).atZone(zoneId).toLocalDate();
        Matcher matcher = FULL_DATE.matcher(str5);
        boolean z3 = true;
        try {
            if (matcher.find()) {
                localDate = LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
            } else {
                Matcher matcher2 = SHORT_DATE.matcher(str5);
                if (matcher2.find()) {
                    LocalDate of = LocalDate.of(localDate.getYear(), Integer.parseInt(matcher2.group(1)), Integer.parseInt(matcher2.group(2)));
                    localDate = (of.isAfter(localDate.plusDays(1L)) && localDate.getMonthValue() == 1 && of.getMonthValue() == 12) ? of.minusYears(1L) : of;
                } else {
                    z3 = false;
                }
            }
            z2 = z3;
        } catch (NumberFormatException | DateTimeException unused) {
            z2 = false;
        }
        return new Result(str7, amount, party(str4, str3), localDate.toString(), clock(str5), z2);
    }

    static Result parsePasted(String str, long j, ZoneId zoneId) {
        return parse("", str, j, zoneId, false);
    }

    private static String party(String str, String str2) {
        Matcher matcher = PARTY.matcher(str);
        while (matcher.find()) {
            String cleanParty = cleanParty(matcher.group(1));
            if (!cleanParty.isEmpty()) {
                return cleanParty;
            }
        }
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        for (String str3 : str.split("\\n")) {
            String trim = str3.trim();
            if (!trim.isEmpty() && !trim.equals(str2)) {
                Pattern pattern = MONEY;
                boolean z = pattern.matcher(trim).find() || TIME.matcher(trim).find();
                String replaceAll = pattern.matcher(TIME.matcher(SHORT_DATE.matcher(FULL_DATE.matcher(trim).replaceAll(" ")).replaceAll(" ")).replaceAll(" ")).replaceAll(" ");
                if (z) {
                    replaceAll = replaceAll.trim().replaceAll("^(?:승인|결제|사용|출금|입금)\\s*[:：]?\\s*", "").replaceAll("\\s*(?:일시불|할부\\s*\\d+\\s*개월|\\d+\\s*개월\\s*할부)\\s*$", "").trim();
                }
                String replaceFirst = replaceAll.trim().replaceFirst("^[0-9*●•-]{5,}\\s+", "");
                if (!replaceFirst.isEmpty() && replaceFirst.length() <= 80 && !replaceFirst.matches("(?s).*(입금|출금|승인|결제|취소|환불|송금|이체|잔액|누적|누계|한도|포인트|일시불|할부|계좌|거래일시|거래시간|고객|발신|수신|이용안내|내역|확인해|감사합니다|[*●•]).*") && !replaceFirst.matches(".*(?:카드|은행)(?:알림)?$") && !replaceFirst.matches("\\[.*\\]") && !replaceFirst.matches("[\\d\\s:/.*()-]+")) {
                    String cleanParty2 = cleanParty(replaceFirst);
                    if (!cleanParty2.isEmpty()) {
                        linkedHashSet.add(cleanParty2);
                    }
                }
            }
        }
        return linkedHashSet.size() == 1 ? (String) linkedHashSet.iterator().next() : "";
    }
}
