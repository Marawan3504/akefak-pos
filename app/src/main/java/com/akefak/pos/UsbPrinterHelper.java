package com.akefak.pos;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;

public class UsbPrinterHelper {
    private static final String ACTION_USB_PERMISSION = "com.akefak.pos.USB_PERMISSION";
    private Context context;
    private UsbManager usbManager;
    private UsbDevice printerDevice;
    private String pendingTextToPrint = null;

    public UsbPrinterHelper(Context context) {
        this.context = context;
        this.usbManager = (UsbManager) context.getSystemService(Context.USB_SERVICE);
        
        IntentFilter filter = new IntentFilter(ACTION_USB_PERMISSION);
        context.registerReceiver(usbReceiver, filter);
    }

    public void printText(String text) {
        findPrinter();
        if (printerDevice == null) {
            Toast.makeText(context, "لم يتم العثور على طابعة USB متصلة!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!usbManager.hasPermission(printerDevice)) {
            pendingTextToPrint = text;
            PendingIntent permissionIntent = PendingIntent.getBroadcast(
                    context, 0, new Intent(ACTION_USB_PERMISSION), PendingIntent.FLAG_IMMUTABLE);
            usbManager.requestPermission(printerDevice, permissionIntent);
        } else {
            sendBytesToPrinter(text);
        }
    }

    private void findPrinter() {
        HashMap<String, UsbDevice> deviceList = usbManager.getDeviceList();
        for (UsbDevice device : deviceList.values()) {
            for (int i = 0; i < device.getInterfaceCount(); i++) {
                UsbInterface usbInterface = device.getInterface(i);
                if (usbInterface.getInterfaceClass() == UsbConstants.USB_CLASS_PRINTER) {
                    printerDevice = device;
                    return;
                }
            }
            printerDevice = device;
        }
    }

    private void sendBytesToPrinter(String text) {
        if (printerDevice == null) return;

        UsbInterface usbInterface = null;
        UsbEndpoint endpointOut = null;

        for (int i = 0; i < printerDevice.getInterfaceCount(); i++) {
            UsbInterface iface = printerDevice.getInterface(i);
            for (int j = 0; j < iface.getEndpointCount(); j++) {
                UsbEndpoint ep = iface.getEndpoint(j);
                if (ep.getDirection() == UsbConstants.USB_DIR_OUT) {
                    usbInterface = iface;
                    endpointOut = ep;
                    break;
                }
            }
            if (usbInterface != null) break;
        }

        if (usbInterface == null || endpointOut == null) {
            Toast.makeText(context, "فشل تحديد مخرج طابعة USB!", Toast.LENGTH_SHORT).show();
            return;
        }

        UsbDeviceConnection connection = usbManager.openDevice(printerDevice);
        if (connection != null && connection.claimInterface(usbInterface, true)) {
            try {
                // تهيئة البرنتر ESC @
                byte[] initCmd = new byte[]{0x1B, 0x40};
                connection.bulkTransfer(endpointOut, initCmd, initCmd.length, 1000);

                // إرسال النص
                byte[] textBytes = text.getBytes(StandardCharsets.UTF_8);
                connection.bulkTransfer(endpointOut, textBytes, textBytes.length, 3000);

                // قص الورقة تلقائياً ESC/POS Cut
                byte[] cutCmd = new byte[]{0x1D, 0x56, 0x42, 0x00};
                connection.bulkTransfer(endpointOut, cutCmd, cutCmd.length, 1000);

            } catch (Exception e) {
                Toast.makeText(context, "خطأ أثناء الطباعة: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            } finally {
                connection.releaseInterface(usbInterface);
                connection.close();
            }
        } else {
            Toast.makeText(context, "فشل الاتصال بالطابعة!", Toast.LENGTH_SHORT).show();
        }
    }

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (ACTION_USB_PERMISSION.equals(action)) {
                synchronized (this) {
                    UsbDevice device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                        if (device != null && pendingTextToPrint != null) {
                            sendBytesToPrinter(pendingTextToPrint);
                            pendingTextToPrint = null;
                        }
                    } else {
                        Toast.makeText(context, "تم رفض صلاحية الـ USB!", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        }
    };
}