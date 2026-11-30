package kr.co.pocketledger;

import java.util.List;

/* loaded from: classes.dex */
final class Asset {
    final boolean archived;
    final String group;
    final boolean hidden;
    final long id;
    final String memo;
    final String name;
    final long opening;
    final int position;

    Asset(long j, String str, String str2, long j2, String str3, int i, boolean z, boolean z2) {
        this.id = j;
        this.group = str;
        this.name = str2;
        this.opening = j2;
        this.memo = str3;
        this.position = i;
        this.hidden = z;
        this.archived = z2;
    }

    long balance(List<Entry> list) {
        long j = this.opening;
        for (Entry entry : list) {
            if (entry.account.equals(this.name)) {
                j += entry.transfer ? (-entry.amount) - entry.fee : entry.income ? entry.amount : -entry.amount;
            }
            if (entry.transfer && entry.toAccount.equals(this.name)) {
                j += entry.amount;
            }
        }
        return j;
    }
}
