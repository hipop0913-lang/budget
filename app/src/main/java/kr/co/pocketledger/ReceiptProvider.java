package kr.co.pocketledger;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/* loaded from: classes.dex */
public final class ReceiptProvider extends ContentProvider {
    static Uri copy(Context context, Uri uri) throws IOException {
        Uri create = create(context);
        File file = file(context, create);
        try {
            InputStream openInputStream = context.getContentResolver().openInputStream(uri);
            try {
                FileOutputStream fileOutputStream = new FileOutputStream(file);
                try {
                    if (openInputStream == null) {
                        throw new IOException("사진 읽기 실패");
                    }
                    byte[] bArr = new byte[8192];
                    long j = 0;
                    while (true) {
                        int read = openInputStream.read(bArr);
                        if (read == -1) {
                            fileOutputStream.close();
                            if (openInputStream != null) {
                                openInputStream.close();
                            }
                            try {
                                validate(context, create);
                                return create;
                            } catch (IOException e) {
                                file.delete();
                                throw e;
                            }
                        }
                        j += read;
                        if (j > 20971520) {
                            throw new IOException("사진은 최대 20MB입니다");
                        }
                        fileOutputStream.write(bArr, 0, read);
                    }
                } finally {
                }
            } finally {
            }
        } catch (IOException | RuntimeException e2) {
            file.delete();
            throw e2;
        }
    }

    static Uri create(Context context) throws IOException {
        File file = new File(context.getFilesDir(), "receipts");
        if (!file.exists() && !file.mkdirs()) {
            throw new IOException("영수증 폴더 생성 실패");
        }
        String str = UUID.randomUUID() + ".jpg";
        new File(file, str).createNewFile();
        return Uri.parse("content://" + context.getPackageName() + ".receipts/" + str);
    }

    static File file(Context context, Uri uri) {
        String lastPathSegment = uri.getLastPathSegment();
        if ((context.getPackageName() + ".receipts").equals(uri.getAuthority()) && uri.getPathSegments().size() == 1 && lastPathSegment != null && lastPathSegment.matches("[a-f0-9-]{36}\\.jpg")) {
            return new File(new File(context.getFilesDir(), "receipts"), lastPathSegment);
        }
        throw new SecurityException("잘못된 영수증 경로");
    }

    static void validate(Context context, Uri uri) throws IOException {
        File file = file(context, uri);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        if (file.length() == 0 || file.length() > 20971520 || options.outWidth <= 0 || options.outHeight <= 0) {
            throw new IOException("사진을 확인해주세요 (최대 20MB)");
        }
    }

    @Override // android.content.ContentProvider
    public int delete(Uri uri, String str, String[] strArr) {
        throw new UnsupportedOperationException();
    }

    @Override // android.content.ContentProvider
    public String getType(Uri uri) {
        file(getContext(), uri);
        return "image/*";
    }

    @Override // android.content.ContentProvider
    public Uri insert(Uri uri, ContentValues contentValues) {
        throw new UnsupportedOperationException();
    }

    @Override // android.content.ContentProvider
    public boolean onCreate() {
        return true;
    }

    @Override // android.content.ContentProvider
    public ParcelFileDescriptor openFile(Uri uri, String str) throws FileNotFoundException {
        int i;
        if (str.equals("r")) {
            i = 268435456;
        } else {
            if (!str.equals("w") && !str.equals("rw") && !str.equals("wt") && !str.equals("rwt")) {
                throw new FileNotFoundException("지원하지 않는 접근");
            }
            i = 872415232;
        }
        return ParcelFileDescriptor.open(file(getContext(), uri), i);
    }

    @Override // android.content.ContentProvider
    public Cursor query(Uri uri, String[] strArr, String str, String[] strArr2, String str2) {
        File file = file(getContext(), uri);
        MatrixCursor matrixCursor = new MatrixCursor(new String[]{"_display_name", "_size"});
        matrixCursor.addRow(new Object[]{"영수증.jpg", Long.valueOf(file.length())});
        return matrixCursor;
    }

    @Override // android.content.ContentProvider
    public int update(Uri uri, ContentValues contentValues, String str, String[] strArr) {
        throw new UnsupportedOperationException();
    }
}
