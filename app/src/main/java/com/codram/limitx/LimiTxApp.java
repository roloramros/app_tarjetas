package com.codram.limitx;

import android.app.Application;
import com.codram.limitx.data.api.ApiClient;

public class LimiTxApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ApiClient.init(this);
    }
}
