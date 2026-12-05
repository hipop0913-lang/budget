package kr.co.pocketledger;

import java.util.function.BiFunction;

/* compiled from: D8$$SyntheticClass */
/* loaded from: classes.dex */
public final /* synthetic */ class Summary$$ExternalSyntheticLambda0 implements BiFunction {
    @Override // java.util.function.BiFunction
    public final Object apply(Object obj, Object obj2) {
        long sum;
        sum = Long.sum(((Long) obj).longValue(), ((Long) obj2).longValue());
        return Long.valueOf(sum);
    }
}
