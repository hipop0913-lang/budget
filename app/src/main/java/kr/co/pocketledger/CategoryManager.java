package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.database.SQLException;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import kr.co.pocketledger.CategoryManager;
import kr.co.pocketledger.CategoryNames;
import kr.co.pocketledger.CategoryOrderView;

/* loaded from: classes.dex */
final class CategoryManager {

    interface Changed {
        void changed(boolean z, String str, String str2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class DestinationPicker extends LedgerScreen {
        DestinationPicker(final NameEditor nameEditor) {
            super(nameEditor.activity);
            LinearLayout linearLayout = toolbar(nameEditor.manager.income ? "수입분류" : "지출분류", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$DestinationPicker$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    CategoryManager.DestinationPicker.this.dismiss();
                }
            });
            linearLayout.setBackgroundColor(-12498829);
            ((TextView) linearLayout.getChildAt(1)).setTextColor(-1);
            ((Button) linearLayout.getChildAt(0)).getCompoundDrawables()[0].setTint(-1);
            TextView text = text("이동할 대분류를 선택해 주세요.", 14, -1);
            text.setPadding(dp(22), 0, 0, 0);
            text.setGravity(16);
            text.setBackgroundColor(-14341296);
            this.root.addView(text, new LinearLayout.LayoutParams(-1, dp(44)));
            ScrollView scrollView = new ScrollView(this.activity);
            LinearLayout col = col();
            scrollView.addView(col);
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            for (final String str : nameEditor.manager.db.roots(nameEditor.manager.income)) {
                if (!str.equals(nameEditor.original) && (nameEditor.original == null || !nameEditor.original.startsWith(str + " › "))) {
                    Button button = button(nameEditor.manager.db.displayCategory(nameEditor.manager.income, str) + "(" + nameEditor.manager.db.children(nameEditor.manager.income, str).size() + ")", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$DestinationPicker$$ExternalSyntheticLambda1
                        @Override // java.lang.Runnable
                        public final void run() {
                            CategoryManager.DestinationPicker.this.lambda$new$0(nameEditor, str);
                        }
                    });
                    button.setGravity(8388627);
                    button.setPadding(dp(22), 0, dp(12), 0);
                    button.setContentDescription("이동할 대분류 " + str);
                    col.addView(button, new LinearLayout.LayoutParams(-1, dp(44)));
                }
            }
            navigation();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$0(NameEditor nameEditor, String str) {
            nameEditor.choose(str, this);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class Manager extends LedgerScreen {
        final Changed changed;
        final LedgerDb db;
        boolean income;
        CategoryOrderView orderList;
        String parent;

        Manager(Activity activity, LedgerDb ledgerDb, boolean z, Changed changed) {
            super(activity);
            this.parent = "";
            this.db = ledgerDb;
            this.income = z;
            this.changed = changed;
            render();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$remove$12(String str, DialogInterface dialogInterface, int i) {
            try {
                this.db.archiveCategory(this.income, str);
                notifyChange(str, "");
                render();
            } catch (SQLException unused) {
                failure("삭제하지 못했습니다");
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$0(DialogInterface dialogInterface, int i) {
            this.income = i == 1;
            this.parent = "";
            render();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$1(View view) {
            new AlertDialog.Builder(this.activity).setItems(new String[]{"지출 분류", "수입 분류"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda7
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    CategoryManager.Manager.this.lambda$render$0(dialogInterface, i);
                }
            }).show();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$10(String str, DialogInterface dialogInterface, int i) {
            int indexOf = (this.parent.isEmpty() ? this.db.roots(this.income) : this.db.children(this.income, this.parent)).indexOf(str);
            if (indexOf >= 0) {
                this.db.moveCategory(this.income, this.parent, str, indexOf + (i == 0 ? -1 : 1));
                notifyChange(null, "");
                render();
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$11(final String str) {
            new AlertDialog.Builder(this.activity).setItems(new String[]{"위로 이동", "아래로 이동"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda6
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    CategoryManager.Manager.this.lambda$render$10(str, dialogInterface, i);
                }
            }).show();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$2() {
            name(this.parent);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$3() {
            name(null);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$4(CompoundButton compoundButton, boolean z) {
            this.activity.getPreferences(0).edit().putBoolean("subcategories", z).apply();
            notifyChange(null, "");
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$5() {
            if (isShowing()) {
                render();
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ boolean lambda$render$6(String str, boolean z, String str2, int i, int i2, List list) {
            try {
                if (!(str.isEmpty() ? this.db.roots(z) : this.db.children(z, str)).equals(list)) {
                    throw new IllegalArgumentException("분류 목록이 변경되었습니다");
                }
                this.db.moveCategory(z, str, str2, i2);
                notifyChange(null, "");
                return true;
            } catch (SQLException | IllegalArgumentException unused) {
                failure("순서를 저장하지 못했습니다. 목록을 다시 확인해주세요.");
                this.root.post(new Runnable() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda5
                    @Override // java.lang.Runnable
                    public final void run() {
                        CategoryManager.Manager.this.lambda$render$5();
                    }
                });
                return false;
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$8(String str) {
            if (!this.parent.isEmpty()) {
                name(str);
            } else {
                this.parent = str;
                render();
            }
        }

        void back() {
            CategoryOrderView categoryOrderView = this.orderList;
            if (categoryOrderView != null && categoryOrderView.dragging()) {
                this.orderList.cancelDrag();
            } else if (this.parent.isEmpty()) {
                dismiss();
            } else {
                this.parent = "";
                render();
            }
        }

        void name(String str) {
            new NameEditor(this, str, this.parent).show();
        }

        void notifyChange(String str, String str2) {
            Changed changed = this.changed;
            if (changed != null) {
                changed.changed(this.income, str, str2);
            }
        }

        @Override // android.app.Dialog
        public void onBackPressed() {
            back();
        }

        /* JADX INFO: Access modifiers changed from: package-private */
        /* renamed from: remove, reason: merged with bridge method [inline-methods] */
        public void lambda$render$7(final String str) {
            new AlertDialog.Builder(this.activity).setTitle("분류를 삭제할까요?").setMessage("선택 목록에서 숨깁니다. 과거 내역과 예산은 유지됩니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda0
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    CategoryManager.Manager.this.lambda$remove$12(str, dialogInterface, i);
                }
            }).show();
        }

        void render() {
            CategoryOrderView categoryOrderView = this.orderList;
            if (categoryOrderView != null) {
                categoryOrderView.cancelDrag();
            }
            this.root.removeAllViews();
            LinearLayout linearLayout = toolbar(this.parent.isEmpty() ? this.income ? "수입분류" : "지출분류" : this.db.displayCategory(this.income, this.parent), new Runnable() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda8
                @Override // java.lang.Runnable
                public final void run() {
                    CategoryManager.Manager.this.back();
                }
            });
            if (this.parent.isEmpty()) {
                View childAt = linearLayout.getChildAt(1);
                childAt.setContentDescription("분류 구분");
                childAt.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda9
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        CategoryManager.Manager.this.lambda$render$1(view);
                    }
                });
            } else {
                linearLayout.addView(icon(R.drawable.ic_edit, "대분류 이름 수정", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda10
                    @Override // java.lang.Runnable
                    public final void run() {
                        CategoryManager.Manager.this.lambda$render$2();
                    }
                }), new LinearLayout.LayoutParams(dp(44), dp(42)));
            }
            Button button = button("＋", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda11
                @Override // java.lang.Runnable
                public final void run() {
                    CategoryManager.Manager.this.lambda$render$3();
                }
            });
            button.setTextSize(26.0f);
            button.setContentDescription("＋ 분류 추가");
            linearLayout.addView(button, new LinearLayout.LayoutParams(dp(48), dp(42)));
            int i = 0;
            if (this.parent.isEmpty()) {
                Switch r1 = new Switch(this.activity);
                r1.setText("소분류 기능");
                r1.setTextSize(14.0f);
                r1.setTextColor(this.colors.ink);
                r1.setPadding(dp(22), 0, dp(22), 0);
                r1.setChecked(this.activity.getPreferences(0).getBoolean("subcategories", true));
                r1.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda12
                    @Override // android.widget.CompoundButton.OnCheckedChangeListener
                    public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                        CategoryManager.Manager.this.lambda$render$4(compoundButton, z);
                    }
                });
                this.root.addView(r1, new LinearLayout.LayoutParams(-1, dp(46)));
            }
            View view = new View(this.activity);
            view.setBackgroundColor(this.colors.background);
            int i2 = 10;
            this.root.addView(view, new LinearLayout.LayoutParams(-1, dp(10)));
            ScrollView scrollView = new ScrollView(this.activity);
            scrollView.setFillViewport(true);
            final boolean z = this.income;
            final String str = this.parent;
            CategoryOrderView categoryOrderView2 = new CategoryOrderView(this.activity, scrollView, new CategoryOrderView.Commit() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda13
                @Override // kr.co.pocketledger.CategoryOrderView.Commit
                public final boolean move(String str2, int i3, int i4, List list) {
                    boolean lambda$render$6;
                    lambda$render$6 = CategoryManager.Manager.this.lambda$render$6(str, z, str2, i3, i4, list);
                    return lambda$render$6;
                }
            });
            this.orderList = categoryOrderView2;
            categoryOrderView2.setBackgroundColor(this.colors.background);
            scrollView.addView(categoryOrderView2);
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            List<String> roots = this.parent.isEmpty() ? this.db.roots(this.income) : this.db.children(this.income, this.parent);
            int i3 = 0;
            while (i3 < roots.size()) {
                final String str2 = roots.get(i3);
                List<String> children = this.parent.isEmpty() ? this.db.children(this.income, str2) : Collections.emptyList();
                LinearLayout row = row();
                row.setPadding(dp(12), i, dp(8), i);
                row.setBackgroundColor(this.colors.surface);
                Button button2 = button("", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda1
                    @Override // java.lang.Runnable
                    public final void run() {
                        CategoryManager.Manager.this.lambda$render$7(str2);
                    }
                });
                button2.setPadding(i, i, i, i);
                button2.setBackground(this.activity.getDrawable(R.drawable.ic_remove_category));
                button2.setContentDescription((this.income ? "수입" : "지출") + " 분류 삭제 " + str2);
                FrameLayout frameLayout = new FrameLayout(this.activity);
                frameLayout.addView(button2, new FrameLayout.LayoutParams(dp(17), dp(17), 17));
                row.addView(frameLayout, new LinearLayout.LayoutParams(dp(34), -1));
                LinearLayout col = col();
                col.setGravity(16);
                col.setPadding(dp(i2), dp(4), 0, dp(4));
                col.addView(text((this.parent.isEmpty() ? this.db.displayCategory(this.income, str2) : this.db.editableCategory(this.income, str2)) + (children.isEmpty() ? "" : " (" + children.size() + ")"), 14, this.colors.ink));
                if (!children.isEmpty()) {
                    ArrayList arrayList = new ArrayList();
                    Iterator<String> it = children.iterator();
                    while (it.hasNext()) {
                        arrayList.add(it.next().substring(str2.length() + 3));
                    }
                    TextView text = text(String.join(", ", arrayList), 11, this.colors.muted);
                    text.setMaxLines(2);
                    text.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(text);
                }
                int i4 = -2;
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
                final Runnable runnable = new Runnable() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda2
                    @Override // java.lang.Runnable
                    public final void run() {
                        CategoryManager.Manager.this.lambda$render$8(str2);
                    }
                };
                row.setContentDescription((this.parent.isEmpty() ? new StringBuilder("소분류 관리 ") : new StringBuilder("소분류 수정 ")).append(str2).toString());
                row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda3
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view2) {
                        runnable.run();
                    }
                });
                Button icon = icon(R.drawable.ic_edit, (this.income ? "수입" : "지출") + " 분류 수정 " + str2, runnable);
                icon.getCompoundDrawables()[0].setTint(this.colors.muted);
                row.addView(icon, new LinearLayout.LayoutParams(dp(44), -1));
                Button icon2 = icon(R.drawable.ic_drag, "분류 순서 " + str2, new Runnable() { // from class: kr.co.pocketledger.CategoryManager$Manager$$ExternalSyntheticLambda4
                    @Override // java.lang.Runnable
                    public final void run() {
                        CategoryManager.Manager.this.lambda$render$11(str2);
                    }
                });
                icon2.getCompoundDrawables()[0].setTint(this.colors.muted);
                row.addView(icon2, new LinearLayout.LayoutParams(dp(34), -1));
                row.setMinimumHeight(dp(43));
                LinearLayout col2 = col();
                if (!this.parent.isEmpty() || children.isEmpty()) {
                    i4 = dp(43);
                }
                col2.addView(row, new LinearLayout.LayoutParams(-1, i4));
                divider(col2);
                categoryOrderView2.addRow(str2, col2, icon2);
                i3++;
                i = 0;
                i2 = 10;
            }
            navigation();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class NameEditor extends LedgerScreen {
        final EditText input;
        final Manager manager;
        final String original;
        String selectedParent;

        NameEditor(Manager manager, String str, String str2) {
            super(manager.activity);
            this.manager = manager;
            this.original = str;
            this.selectedParent = str != null ? str.contains(" › ") ? str.substring(0, str.lastIndexOf(" › ")) : "" : str2;
            EditText editText = new EditText(this.activity);
            this.input = editText;
            editText.setContentDescription("분류 이름");
            editText.setSingleLine();
            editText.setTextColor(this.colors.ink);
            editText.setTextSize(16.0f);
            editText.setHint("");
            editText.setPadding(dp(10), 0, dp(10), 0);
            editText.setBackgroundColor(0);
            editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
            editText.setShowSoftInputOnFocus(true);
            editText.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.CategoryManager$NameEditor$$ExternalSyntheticLambda5
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    CategoryManager.NameEditor.this.lambda$new$0(view);
                }
            });
            if (str != null) {
                editText.setText(manager.db.editableCategory(manager.income, str));
            }
            form();
            setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.CategoryManager$NameEditor$$ExternalSyntheticLambda6
                @Override // android.content.DialogInterface.OnShowListener
                public final void onShow(DialogInterface dialogInterface) {
                    CategoryManager.NameEditor.this.lambda$new$1(dialogInterface);
                }
            });
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void choose(final String str, final LedgerScreen ledgerScreen) {
            if (this.original == null) {
                this.selectedParent = str;
                ledgerScreen.dismiss();
                form();
                keyboard(this.input);
                return;
            }
            try {
                final CategoryNames.Parsed value = value();
                String displayCategory = this.manager.db.displayCategory(this.manager.income, this.original);
                String displayCategory2 = this.manager.db.displayCategory(this.manager.income, str);
                String str2 = displayCategory + "을(를) " + displayCategory2 + "의 소분류로 변경합니다.";
                if (!this.original.contains(" › ")) {
                    str2 = str2 + " 기존 하위분류도 모두 " + displayCategory2 + " 바로 아래의 소분류로 이동합니다.";
                }
                new AlertDialog.Builder(this.activity).setMessage(str2 + " 같은 이름의 소분류는 합쳐집니다. 변경하시겠습니까?").setNegativeButton("아니오", (DialogInterface.OnClickListener) null).setPositiveButton("예", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.CategoryManager$NameEditor$$ExternalSyntheticLambda4
                    @Override // android.content.DialogInterface.OnClickListener
                    public final void onClick(DialogInterface dialogInterface, int i) {
                        CategoryManager.NameEditor.this.lambda$choose$3(str, value, ledgerScreen, dialogInterface, i);
                    }
                }).show();
            } catch (IllegalArgumentException e) {
                this.input.setError(e.getMessage());
                ledgerScreen.dismiss();
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void chooseParent() {
            hideKeyboard();
            new DestinationPicker(this).show();
        }

        private void field(LinearLayout linearLayout, String str, View view) {
            LinearLayout row = row();
            TextView text = text(str, 14, this.colors.muted);
            text.setGravity(16);
            row.addView(text, new LinearLayout.LayoutParams(dp(58), -1));
            row.addView(view, new LinearLayout.LayoutParams(0, -1, 1.0f));
            linearLayout.addView(row, new LinearLayout.LayoutParams(-1, dp(48)));
            LinearLayout row2 = row();
            row2.addView(new View(this.activity), new LinearLayout.LayoutParams(dp(58), dp(1)));
            View view2 = new View(this.activity);
            view2.setBackgroundColor(this.colors.line);
            row2.addView(view2, new LinearLayout.LayoutParams(0, dp(1), 1.0f));
            linearLayout.addView(row2);
        }

        private void form() {
            if (this.input.getParent() != null) {
                ((ViewGroup) this.input.getParent()).removeView(this.input);
            }
            this.root.removeAllViews();
            boolean isEmpty = this.selectedParent.isEmpty();
            LinearLayout linearLayout = toolbar(!isEmpty ? "소분류" : this.original == null ? this.manager.income ? "수입분류" : "지출분류" : "분류수정", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$NameEditor$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    CategoryManager.NameEditor.this.dismiss();
                }
            });
            Button button = button(!isEmpty ? "대분류로" : "소분류로", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$NameEditor$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    CategoryManager.NameEditor.this.lambda$form$2();
                }
            });
            button.setContentDescription(isEmpty ? "소분류로" : "대분류로");
            button.setTextSize(10.0f);
            GradientDrawable shape = shape(this.colors.surface, 5);
            shape.setStroke(dp(1), this.colors.muted);
            button.setBackground(shape);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(64), dp(26));
            layoutParams.setMargins(0, 0, dp(14), 0);
            linearLayout.addView(button, layoutParams);
            LinearLayout col = col();
            col.setPadding(dp(!isEmpty ? 18 : 10), dp(12), dp(18), 0);
            this.root.addView(col);
            if (isEmpty) {
                this.input.setPadding(dp(10), 0, dp(10), 0);
                col.addView(this.input, new LinearLayout.LayoutParams(-1, dp(38)));
                divider(col);
            } else {
                Button button2 = button(this.manager.db.displayCategory(this.manager.income, this.selectedParent), new Runnable() { // from class: kr.co.pocketledger.CategoryManager$NameEditor$$ExternalSyntheticLambda2
                    @Override // java.lang.Runnable
                    public final void run() {
                        CategoryManager.NameEditor.this.chooseParent();
                    }
                });
                button2.setGravity(8388627);
                button2.setPadding(dp(10), 0, 0, 0);
                button2.setTextSize(16.0f);
                button2.setContentDescription("상위 분류 선택");
                field(col, "분류", button2);
                this.input.setPadding(dp(10), 0, 0, 0);
                field(col, "소분류", this.input);
            }
            this.positive = button("저장하기", new Runnable() { // from class: kr.co.pocketledger.CategoryManager$NameEditor$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    CategoryManager.NameEditor.this.save();
                }
            });
            this.positive.setTextColor(-1);
            this.positive.setTextSize(15.0f);
            this.positive.setBackground(shape(this.colors.accent, 6));
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, dp(!isEmpty ? 44 : 43));
            layoutParams2.setMargins(dp(14), dp(!isEmpty ? 36 : 34), dp(14), 0);
            this.root.addView(this.positive, layoutParams2);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$choose$3(String str, CategoryNames.Parsed parsed, LedgerScreen ledgerScreen, DialogInterface dialogInterface, int i) {
            try {
                for (Map.Entry<String, String> entry : this.manager.db.moveCategoryUnder(this.manager.income, this.original, str, parsed.name, parsed.icon).entrySet()) {
                    this.manager.notifyChange(entry.getKey(), entry.getValue());
                }
                this.manager.parent = str;
                this.manager.render();
                ledgerScreen.dismiss();
                dismiss();
            } catch (SQLException | IllegalArgumentException e) {
                failure(e instanceof IllegalArgumentException ? e.getMessage() : "분류를 이동하지 못했습니다");
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$form$2() {
            if (this.selectedParent.isEmpty()) {
                chooseParent();
                return;
            }
            hideKeyboard();
            this.selectedParent = "";
            form();
            keyboard(this.input);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$0(View view) {
            keyboard(this.input);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$1(DialogInterface dialogInterface) {
            EditText editText = this.input;
            editText.setSelection(editText.length());
            keyboard(this.input);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void save() {
            Manager manager;
            try {
                CategoryNames.Parsed value = value();
                if (!this.selectedParent.isEmpty() && !this.manager.db.roots(this.manager.income).contains(this.selectedParent)) {
                    throw new IllegalArgumentException("상위 분류를 다시 선택해주세요");
                }
                String str = this.selectedParent.isEmpty() ? value.name : this.selectedParent + " › " + value.name;
                this.manager.db.saveCategory(this.manager.income, this.original, str, value.icon);
                this.manager.notifyChange(this.original, str);
                String str2 = this.original;
                if (str2 == null || !str2.equals(this.manager.parent)) {
                    manager = this.manager;
                    str = this.selectedParent;
                } else {
                    manager = this.manager;
                }
                manager.parent = str;
                this.manager.render();
                hideKeyboard();
                dismiss();
            } catch (SQLException unused) {
                this.input.setError("분류를 저장하지 못했습니다");
            } catch (IllegalArgumentException e) {
                this.input.setError(e.getMessage());
            }
        }

        private CategoryNames.Parsed value() {
            return CategoryNames.parse(this.input.getText().toString());
        }
    }

    CategoryManager() {
    }

    static void closeAll(Activity activity) {
        LedgerScreen.closeAll(activity);
    }

    static void show(Activity activity, LedgerDb ledgerDb, boolean z, Changed changed) {
        new Manager(activity, ledgerDb, z, changed).show();
    }
}
