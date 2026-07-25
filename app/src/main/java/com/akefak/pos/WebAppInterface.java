package com.akefak.pos;

import android.content.Context;
import android.webkit.JavascriptInterface;

public class WebAppInterface {
    private Context mContext;
    private UsbPrinterHelper printerHelper;

    public WebAppInterface(Context c, UsbPrinterHelper helper) {
        mContext = c;
        this.printerHelper = helper;
    }

    @JavascriptInterface
    public void printReceipt(String receiptText) {
        if (printerHelper != null) {
            printerHelper.printText(receiptText);
        }
    }
}