package com.example.kasir

/**
 * Injects Web Bluetooth (`navigator.bluetooth`), WebUSB (`navigator.usb`), and
 * print-hook (`window.print`, `window.open().print`, `iframe.contentWindow.print`)
 * polyfills so the Bakmie Judes web app's OWN thermal receipt generator and
 * Bluetooth/USB buttons work seamlessly inside Android WebView.
 */
object KasirPrinterBridgeScript {

    val SCRIPT: String = """
        (function() {
            if (!window.AndroidPrinter || window.__judesNativeBridgeReady) return;
            window.__judesNativeBridgeReady = true;

            function toBase64(data) {
                var bytes;
                if (data instanceof Uint8Array) {
                    bytes = data;
                } else if (data instanceof ArrayBuffer) {
                    bytes = new Uint8Array(data);
                } else if (ArrayBuffer.isView(data)) {
                    bytes = new Uint8Array(data.buffer, data.byteOffset, data.byteLength);
                } else if (typeof data === 'string') {
                    var arr = new Uint8Array(data.length);
                    for (var s = 0; s < data.length; s++) arr[s] = data.charCodeAt(s) & 0xFF;
                    bytes = arr;
                } else {
                    return '';
                }
                var binary = '';
                var step = 0x8000;
                for (var i = 0; i < bytes.length; i += step) {
                    var chunk = bytes.subarray(i, Math.min(i + step, bytes.length));
                    binary += String.fromCharCode.apply(null, chunk);
                }
                return btoa(binary);
            }

            function getPrinterMeta() {
                try {
                    return JSON.parse(window.AndroidPrinter.getSelectedPrinterJson() || '{}');
                } catch (e) {
                    return { connected: false, name: 'Printer Thermal', address: '' };
                }
            }

            function sendRawBytes(data) {
                var b64 = toBase64(data);
                if (!b64) return Promise.resolve();
                try {
                    window.AndroidPrinter.writeEscPosBase64(b64);
                    return Promise.resolve();
                } catch (e) {
                    return Promise.reject(e);
                }
            }

            function normalizeUuid(uuid, fallback) {
                if (uuid === undefined || uuid === null || uuid === '') return fallback;
                if (typeof uuid === 'number') {
                    var hex = uuid.toString(16);
                    while (hex.length < 4) hex = '0' + hex;
                    return '0000' + hex + '-0000-1000-8000-00805f9b34fb';
                }
                return String(uuid);
            }

            window.__judesPendingBtRequests = window.__judesPendingBtRequests || {};
            var btReqCounter = 1;

            function createMockCharacteristic(uuid) {
                var noop = function() {};
                var normalized = normalizeUuid(uuid, '00002af1-0000-1000-8000-00805f9b34fb');
                return {
                    uuid: normalized,
                    properties: {
                        write: true,
                        writeWithoutResponse: true,
                        read: false,
                        notify: false,
                        indicate: false
                    },
                    writeValue: function(value) { return sendRawBytes(value); },
                    writeValueWithoutResponse: function(value) { return sendRawBytes(value); },
                    writeValueWithResponse: function(value) { return sendRawBytes(value); },
                    startNotifications: function() { return Promise.resolve(this); },
                    stopNotifications: function() { return Promise.resolve(this); },
                    addEventListener: noop,
                    removeEventListener: noop
                };
            }

            function createMockService(uuid) {
                var normalized = normalizeUuid(uuid, '000018f0-0000-1000-8000-00805f9b34fb');
                var ch = createMockCharacteristic('00002af1-0000-1000-8000-00805f9b34fb');
                return {
                    uuid: normalized,
                    isPrimary: true,
                    getCharacteristic: function(cu) { return Promise.resolve(createMockCharacteristic(cu)); },
                    getCharacteristics: function() { return Promise.resolve([ch]); }
                };
            }

            function createMockBtDevice(meta) {
                var listeners = {};
                var svc = createMockService('000018f0-0000-1000-8000-00805f9b34fb');
                var device = {
                    id: meta.address || 'native-bt-printer',
                    name: meta.name || 'Printer Thermal',
                    gatt: null,
                    addEventListener: function(type, cb) {
                        listeners[type] = listeners[type] || [];
                        listeners[type].push(cb);
                    },
                    removeEventListener: function(type, cb) {
                        if (!listeners[type]) return;
                        listeners[type] = listeners[type].filter(function(fn) { return fn !== cb; });
                    }
                };
                device.gatt = {
                    device: device,
                    connected: !!meta.connected,
                    connect: function() {
                        var fresh = getPrinterMeta();
                        if (fresh.connected && fresh.mode === 'BLUETOOTH') {
                            device.id = fresh.address || device.id;
                            device.name = fresh.name || device.name;
                            device.gatt.connected = true;
                            return Promise.resolve(device.gatt);
                        }
                        if (meta.connected) {
                            device.gatt.connected = true;
                            return Promise.resolve(device.gatt);
                        }
                        return Promise.reject(new DOMException('Printer Bluetooth belum terhubung.', 'NetworkError'));
                    },
                    disconnect: function() {
                        device.gatt.connected = false;
                        (listeners['gattserverdisconnected'] || []).forEach(function(fn) {
                            try { fn({ target: device }); } catch (e) {}
                        });
                    },
                    getPrimaryService: function(uuid) { return Promise.resolve(createMockService(uuid)); },
                    getPrimaryServices: function() { return Promise.resolve([svc]); }
                };
                return device;
            }

            window.__judesResolveBtRequest = function(requestId, printerMeta) {
                var pending = window.__judesPendingBtRequests[requestId];
                if (!pending) return;
                delete window.__judesPendingBtRequests[requestId];
                var meta = printerMeta;
                if (typeof meta === 'string') {
                    try { meta = JSON.parse(meta); } catch (e) { meta = getPrinterMeta(); }
                }
                if (meta && meta.connected) {
                    pending.resolve(createMockBtDevice(meta));
                } else {
                    pending.reject(new DOMException('Printer Bluetooth belum dipilih.', 'NotFoundError'));
                }
            };

            window.__judesRejectBtRequest = function(requestId, reason) {
                var pending = window.__judesPendingBtRequests[requestId];
                if (!pending) return;
                delete window.__judesPendingBtRequests[requestId];
                pending.reject(new DOMException(reason || 'Koneksi printer Bluetooth dibatalkan.', 'NotFoundError'));
            };

            // 1. Web Bluetooth polyfill -> dedicated Bluetooth picker + Classic SPP bridge
            var btShim = {
                getAvailability: function() {
                    try {
                        if (window.AndroidPrinter.isBluetoothAvailable) {
                            return Promise.resolve(!!window.AndroidPrinter.isBluetoothAvailable());
                        }
                    } catch (e) {}
                    return Promise.resolve(true);
                },
                getDevices: function() {
                    var meta = getPrinterMeta();
                    return Promise.resolve(
                        meta.connected && meta.mode === 'BLUETOOTH' ? [createMockBtDevice(meta)] : []
                    );
                },
                requestDevice: function() {
                    return new Promise(function(resolve, reject) {
                        try {
                            if (window.AndroidPrinter.requestBluetoothPrinterAsync) {
                                var reqId = 'bt_' + Date.now() + '_' + (btReqCounter++);
                                window.__judesPendingBtRequests[reqId] = { resolve: resolve, reject: reject };
                                window.AndroidPrinter.requestBluetoothPrinterAsync(reqId);
                                return;
                            }
                            var ready = window.AndroidPrinter.requestBluetoothPrinter();
                            var meta = getPrinterMeta();
                            if (ready && meta.connected) {
                                resolve(createMockBtDevice(meta));
                            } else {
                                reject(new DOMException('Pilih printer Bluetooth lalu coba kembali.', 'NotFoundError'));
                            }
                        } catch (e) {
                            reject(e);
                        }
                    });
                }
            };
            try {
                Object.defineProperty(navigator, 'bluetooth', {
                    value: btShim,
                    configurable: true
                });
            } catch (e) {
                navigator.bluetooth = btShim;
            }

            function createMockUsbDevice(meta) {
                var epOut = { endpointNumber: 1, direction: 'out', type: 'bulk', packetSize: 64 };
                var iface = {
                    interfaceNumber: 0,
                    claimed: true,
                    alternate: {
                        alternateSetting: 0,
                        interfaceClass: 7,
                        endpoints: [epOut]
                    },
                    alternates: [{
                        alternateSetting: 0,
                        interfaceClass: 7,
                        endpoints: [epOut]
                    }]
                };
                return {
                    vendorId: meta.vendorId || 0x0416,
                    productId: meta.productId || 0x5011,
                    productName: meta.name || 'Printer USB Thermal',
                    manufacturerName: 'Thermal Printer',
                    serialNumber: meta.address || 'usb-printer',
                    opened: true,
                    configuration: { configurationValue: 1, interfaces: [iface] },
                    configurations: [{ configurationValue: 1, interfaces: [iface] }],
                    open: function() { return Promise.resolve(); },
                    close: function() { return Promise.resolve(); },
                    selectConfiguration: function() { return Promise.resolve(); },
                    claimInterface: function() { return Promise.resolve(); },
                    releaseInterface: function() { return Promise.resolve(); },
                    transferOut: function(endpointNumber, data) {
                        return sendRawBytes(data).then(function() {
                            var len = data && data.byteLength ? data.byteLength : 0;
                            return { bytesWritten: len, status: 'ok' };
                        });
                    },
                    transferIn: function() {
                        return Promise.resolve({ data: new DataView(new ArrayBuffer(0)), status: 'ok' });
                    }
                };
            }

            // 2. WebUSB polyfill -> native Android USB OTG / active printer bridge
            var usbShim = {
                getDevices: function() {
                    var meta = getPrinterMeta();
                    return Promise.resolve(meta.connected && meta.mode === 'USB' ? [createMockUsbDevice(meta)] : []);
                },
                requestDevice: function() {
                    return new Promise(function(resolve, reject) {
                        try {
                            var ready = window.AndroidPrinter.requestUsbPrinter();
                            var meta = getPrinterMeta();
                            if (ready && meta.connected) {
                                resolve(createMockUsbDevice(meta));
                            } else {
                                reject(new DOMException('Sambungkan kabel OTG lalu pilih printer USB di panel Printer Judes Kasir.', 'NotFoundError'));
                            }
                        } catch (e) {
                            reject(e);
                        }
                    });
                },
                addEventListener: function() {},
                removeEventListener: function() {}
            };
            try {
                Object.defineProperty(navigator, 'usb', {
                    value: usbShim,
                    configurable: true
                });
            } catch (e) {
                navigator.usb = usbShim;
            }

            // Helper: collect printable HTML snapshot preserving active <style> tags
            function extractPrintableHtml(doc) {
                try {
                    if (!doc) return '';
                    var styles = '';
                    var styleNodes = doc.querySelectorAll('style, link[rel="stylesheet"]');
                    for (var i = 0; i < styleNodes.length; i++) {
                        styles += styleNodes[i].outerHTML + '\n';
                    }
                    var receipt = doc.querySelector('[data-receipt], #print-area, #receipt, .print-area, .receipt, .struk');
                    var bodyHtml = receipt ? receipt.outerHTML : (doc.body ? doc.body.innerHTML : '');
                    return '<!DOCTYPE html><html><head><meta charset="utf-8">' + styles + '</head><body>' + bodyHtml + '</body></html>';
                } catch (e) {
                    return '';
                }
            }

            // 3. Intercept top-level window.print()
            window.print = function() {
                var html = extractPrintableHtml(document);
                if (html && window.AndroidPrinter.printHtml) {
                    window.AndroidPrinter.printHtml(html);
                } else {
                    window.AndroidPrinter.print();
                }
            };

            // 4. Intercept window.open().document.write(receiptHtml) + print()
            var nativeOpen = window.open;
            window.open = function(url, name, features) {
                // Only intercept blank / receipt popup print windows
                if (!url || url === '' || url === 'about:blank' || String(url).indexOf('blob:') === 0) {
                    var buffer = '';
                    var sent = false;
                    var flushPrint = function() {
                        if (sent) return;
                        sent = true;
                        var payload = buffer.trim();
                        if (payload && window.AndroidPrinter.printHtml) {
                            window.AndroidPrinter.printHtml(payload);
                        } else {
                            window.AndroidPrinter.print();
                        }
                    };
                    return {
                        closed: false,
                        document: {
                            open: function() { buffer = ''; },
                            write: function(str) { buffer += (str || ''); },
                            writeln: function(str) { buffer += (str || '') + '\n'; },
                            close: function() {},
                            body: { innerHTML: '' }
                        },
                        focus: function() {},
                        print: function() { flushPrint(); },
                        close: function() { this.closed = true; },
                        addEventListener: function(ev, cb) {
                            if (ev === 'load' && typeof cb === 'function') {
                                setTimeout(cb, 20);
                            }
                        },
                        removeEventListener: function() {},
                        setTimeout: window.setTimeout.bind(window)
                    };
                }
                return nativeOpen ? nativeOpen.apply(window, arguments) : null;
            };

            // 5. Intercept hidden iframe.contentWindow.print() used by React/thermal auto-print
            try {
                var desc = Object.getOwnPropertyDescriptor(HTMLIFrameElement.prototype, 'contentWindow');
                if (desc && desc.get) {
                    Object.defineProperty(HTMLIFrameElement.prototype, 'contentWindow', {
                        configurable: true,
                        get: function() {
                            var cw = desc.get.call(this);
                            if (cw && !cw.__judesPrintHooked) {
                                try {
                                    cw.__judesPrintHooked = true;
                                    cw.print = function() {
                                        var iframeDoc = cw.document;
                                        var html = iframeDoc && iframeDoc.documentElement
                                            ? '<!DOCTYPE html>' + iframeDoc.documentElement.outerHTML
                                            : extractPrintableHtml(iframeDoc);
                                        if (html && window.AndroidPrinter.printHtml) {
                                            window.AndroidPrinter.printHtml(html);
                                        } else {
                                            window.AndroidPrinter.print();
                                        }
                                    };
                                } catch (err) {}
                            }
                            return cw;
                        }
                    });
                }
            } catch (e) {}
        })();
    """.trimIndent()

    /**
     * Wraps captured receipt HTML with crisp thermal-roll styling matching 58mm or 80mm width
     * so offscreen rendering / Android PrintManager prints the exact receipt cleanly.
     */
    fun wrapReceiptHtml(rawHtml: String, paperWidthMm: Int): String {
        val trimmed = rawHtml.trim()
        val widthCss = if (paperWidthMm >= 80) "76mm" else "54mm"
        val thermalStyle = """
            <style id="judes-thermal-override">
                @page { size: ${paperWidthMm}mm auto; margin: 0mm; }
                html, body {
                    background: #ffffff !important;
                    color: #000000 !important;
                    margin: 0 !important;
                    padding: 2mm !important;
                    width: $widthCss !important;
                    max-width: $widthCss !important;
                    box-sizing: border-box !important;
                    -webkit-print-color-adjust: exact !important;
                    print-color-adjust: exact !important;
                }
                * { color: #000000 !important; box-shadow: none !important; }
                img { max-width: 100% !important; height: auto !important; }
            </style>
        """.trimIndent()

        return when {
            trimmed.contains("</head>", ignoreCase = true) -> {
                trimmed.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "$thermalStyle</head>")
            }
            trimmed.contains("<html", ignoreCase = true) -> {
                trimmed.replaceFirst(Regex("<body", RegexOption.IGNORE_CASE), "<head>$thermalStyle</head><body")
            }
            else -> {
                """<!DOCTYPE html><html><head><meta charset="utf-8">$thermalStyle</head><body>$trimmed</body></html>"""
            }
        }
    }
}
