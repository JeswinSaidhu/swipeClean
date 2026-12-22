package com.local.swipeclean.shizuku;

import android.os.ParcelFileDescriptor;
import com.local.swipeclean.shizuku.FileNodeParcelable;

interface IPrivilegedFileService {
    List<FileNodeParcelable> listEntries(String dirPath) = 1;
    ParcelFileDescriptor openReadOnly(String filePath) = 2;
    boolean deleteFile(String filePath) = 3;
    boolean exists(String filePath) = 4;
    String computeSha256(String filePath) = 5;
    void destroy() = 16777114;
}
