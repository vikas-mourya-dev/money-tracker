package com.moneytracker.common.storage;

import java.io.IOException;
import java.io.InputStream;

/** Where uploaded files live. The local disk is used for now; an S3-style store can replace it later. */
public interface FileStorage {

    void save(String key, InputStream content) throws IOException;

    InputStream open(String key) throws IOException;

    void delete(String key) throws IOException;
}
