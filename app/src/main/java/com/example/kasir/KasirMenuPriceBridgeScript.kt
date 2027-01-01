package com.example.kasir

/**
 * Persists and re-applies Bakmie Judes menu price/name edits across reloads and
 * daily resets inside the Android WebView.
 *
 * Works via two non-destructive mechanisms:
 * 1. Snapshots & restores menu/price keys written to `localStorage` natively.
 * 2. Listens to & re-applies saved price overrides inside the web page's
 *    "Ubah Nama & Harga Menu Bawaan" section using React-compatible input events.
 */
object KasirMenuPriceBridgeScript {

    val SCRIPT: String = """
        (function() {
            if (!window.AndroidMenu || window.__judesMenuBridgeReady) return;
            window.__judesMenuBridgeReady = true;

            var INCLUDE_KEYS = ['menu', 'harga', 'price', 'override', 'catalog', 'bawaan'];
            var EXCLUDE_KEYS = [
                'auth', 'token', 'session', 'cookie', 'user', 'login', 'pass',
                'cart', 'keranjang', 'order', 'pesanan', 'queue', 'antrean',
                'printer', 'bluetooth', 'usb', 'theme', 'dark', 'sound', 'notif', 'toast'
            ];

            var isApplying = false;
            var applyTimer = null;
            var cachedOverrides = [];

            function normalizeText(value) {
                return String(value || '').trim().toLowerCase().replace(/\s+/g, ' ');
            }

            function parseDigits(value) {
                var clean = String(value || '').replace(/[^0-9]/g, '');
                if (!clean) return 0;
                var n = parseInt(clean, 10);
                return isFinite(n) && n > 0 ? n : 0;
            }

            function isMenuStorageKey(key) {
                var lower = String(key || '').trim().toLowerCase();
                if (!lower || lower.length > 120) return false;
                for (var i = 0; i < EXCLUDE_KEYS.length; i++) {
                    if (lower.indexOf(EXCLUDE_KEYS[i]) !== -1) return false;
                }
                for (var j = 0; j < INCLUDE_KEYS.length; j++) {
                    if (lower.indexOf(INCLUDE_KEYS[j]) !== -1) return true;
                }
                return false;
            }

            function isNonEmptySnapshotValue(val) {
                if (typeof val !== 'string') return false;
                var t = val.trim();
                return t.length > 0 && t !== '{}' && t !== '[]' && t !== 'null';
            }

            // 1. Restore missing/reset menu localStorage keys from native Android storage
            try {
                var rawSnap = window.AndroidMenu.getStorageSnapshotJson() || '{}';
                var snap = JSON.parse(rawSnap);
                Object.keys(snap).forEach(function(k) {
                    if (!isMenuStorageKey(k)) return;
                    var savedVal = snap[k];
                    if (!isNonEmptySnapshotValue(savedVal)) return;
                    var currentVal = null;
                    try { currentVal = window.localStorage.getItem(k); } catch (e) {}
                    if (!isNonEmptySnapshotValue(currentVal)) {
                        try { window.localStorage.setItem(k, savedVal); } catch (e) {}
                    }
                });
            } catch (e) {}

            // Capture any existing non-empty menu keys already present in localStorage
            try {
                for (var lsIdx = 0; lsIdx < window.localStorage.length; lsIdx++) {
                    var lsKey = window.localStorage.key(lsIdx);
                    if (lsKey && isMenuStorageKey(lsKey)) {
                        var lsVal = window.localStorage.getItem(lsKey);
                        if (isNonEmptySnapshotValue(lsVal)) {
                            window.AndroidMenu.saveStorageSnapshot(lsKey, lsVal);
                        }
                    }
                }
            } catch (e) {}

            // Hook future localStorage writes for menu keys so edits are backed up immediately
            try {
                var origSetItem = Storage.prototype.setItem;
                Storage.prototype.setItem = function(key, value) {
                    origSetItem.apply(this, arguments);
                    try {
                        if (this === window.localStorage && isMenuStorageKey(key) && isNonEmptySnapshotValue(String(value))) {
                            window.AndroidMenu.saveStorageSnapshot(String(key), String(value));
                        }
                    } catch (e) {}
                };
            } catch (e) {}

            function loadNativeOverrides() {
                try {
                    var raw = window.AndroidMenu.getOverridesJson() || '[]';
                    var parsed = JSON.parse(raw);
                    cachedOverrides = Array.isArray(parsed) ? parsed : [];
                } catch (e) {
                    cachedOverrides = [];
                }
                return cachedOverrides;
            }

            function findOverride(name) {
                var target = normalizeText(name);
                if (!target) return null;
                for (var i = 0; i < cachedOverrides.length; i++) {
                    var o = cachedOverrides[i];
                    if (normalizeText(o.originalName) === target || normalizeText(o.displayName) === target) {
                        return o;
                    }
                }
                return null;
            }

            function setReactInputValue(input, nextValue) {
                try {
                    var proto = Object.getPrototypeOf(input);
                    var desc = Object.getOwnPropertyDescriptor(proto, 'value')
                        || Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
                    if (desc && desc.set) {
                        desc.set.call(input, String(nextValue));
                    } else {
                        input.value = String(nextValue);
                    }
                    input.dispatchEvent(new Event('input', { bubbles: true }));
                    input.dispatchEvent(new Event('change', { bubbles: true }));
                } catch (e) {}
            }

            // Walk upward from an element matching "Harga awal:" to locate its menu item card
            function findMenuCard(metaEl) {
                var node = metaEl;
                for (var depth = 0; depth < 6 && node && node !== document.body; depth++) {
                    var input = node.querySelector && node.querySelector('input');
                    if (input) {
                        var metaCount = (node.innerText || '').match(/Harga awal:/gi);
                        if (!metaCount || metaCount.length === 1) {
                            return node;
                        }
                    }
                    node = node.parentElement;
                }
                return null;
            }

            function extractCardMetadata(card, metaText) {
                var priceInput = card.querySelector('input[type="number"], input[inputmode="numeric"], input[type="text"]');
                if (!priceInput) return null;

                var originalPrice = 0;
                var category = '';
                var priceMatch = metaText.match(/Harga awal:\s*Rp\s*([0-9.,]+)/i);
                if (priceMatch && priceMatch[1]) {
                    originalPrice = parseDigits(priceMatch[1]);
                }
                var catMatch = metaText.split(/·\s*Harga awal:/i);
                if (catMatch.length > 1) {
                    category = catMatch[0].trim();
                }

                // First meaningful line of text inside the card is usually the menu item name
                var lines = (card.innerText || '').split('\n')
                    .map(function(s) { return s.trim(); })
                    .filter(function(s) {
                        if (!s) return false;
                        var l = s.toLowerCase();
                        return l !== 'habis' && l !== 'tersedia' && l !== 'edit' && l !== 'rp'
                            && l.indexOf('harga awal:') === -1;
                    });
                var rawName = lines.length > 0 ? lines[0] : '';
                if (!rawName || rawName === '...' || rawName.length < 2) return null;

                return {
                    originalName: rawName,
                    originalPrice: originalPrice,
                    currentPrice: parseDigits(priceInput.value) || originalPrice,
                    category: category,
                    input: priceInput
                };
            }

            function collectMenuRows() {
                var rows = [];
                var seenCards = [];
                var candidates = document.querySelectorAll('p, div, span, small');
                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (el.children && el.children.length > 2) continue;
                    var text = (el.textContent || '').trim();
                    if (!text || text.indexOf('Harga awal:') === -1) continue;
                    var card = findMenuCard(el);
                    if (!card || seenCards.indexOf(card) !== -1) continue;
                    seenCards.push(card);
                    var meta = extractCardMetadata(card, text);
                    if (meta) {
                        rows.push({ card: card, meta: meta });
                    }
                }
                return rows;
            }

            function bindPriceInputListener(row) {
                var input = row.meta.input;
                if (input.__judesPriceHooked) return;
                input.__judesPriceHooked = true;

                var commitChange = function() {
                    if (isApplying) return;
                    var newPrice = parseDigits(input.value);
                    if (newPrice <= 0) return;
                    try {
                        input.dataset.judesAppliedPrice = String(newPrice);
                        window.AndroidMenu.savePriceOverride(
                            row.meta.originalName,
                            row.meta.originalName,
                            newPrice,
                            row.meta.originalPrice,
                            row.meta.category
                        );
                    } catch (e) {}
                };
                input.addEventListener('change', commitChange);
                input.addEventListener('blur', commitChange);
            }

            function applyOverridesToDom() {
                if (isApplying) return;
                var rows = collectMenuRows();
                if (rows.length === 0) return;

                isApplying = true;
                try {
                    for (var i = 0; i < rows.length; i++) {
                        var row = rows[i];
                        bindPriceInputListener(row);
                        var override = findOverride(row.meta.originalName);
                        if (!override) continue;
                        var input = row.meta.input;
                        if (document.activeElement === input) continue;

                        var targetPrice = parseDigits(override.customPrice);
                        if (targetPrice <= 0) continue;
                        var currentPrice = parseDigits(input.value);
                        if (currentPrice !== targetPrice) {
                            input.dataset.judesAppliedPrice = String(targetPrice);
                            var formatted = (input.type === 'number')
                                ? String(targetPrice)
                                : targetPrice.toLocaleString('id-ID');
                            setReactInputValue(input, formatted);
                        }
                    }
                } finally {
                    isApplying = false;
                }
            }

            function scheduleApply(delayMs) {
                if (applyTimer) clearTimeout(applyTimer);
                applyTimer = setTimeout(applyOverridesToDom, delayMs || 250);
            }

            window.__judesUpdateMenuOverrides = function(overridesJson) {
                try {
                    var parsed = typeof overridesJson === 'string' ? JSON.parse(overridesJson) : overridesJson;
                    cachedOverrides = Array.isArray(parsed) ? parsed : [];
                } catch (e) {
                    loadNativeOverrides();
                }
                scheduleApply(50);
            };

            window.__judesScrapeMenuItems = function() {
                var rows = collectMenuRows();
                var out = rows.map(function(r) {
                    return {
                        originalName: r.meta.originalName,
                        currentPrice: parseDigits(r.meta.input.value) || r.meta.originalPrice,
                        originalPrice: r.meta.originalPrice,
                        category: r.meta.category
                    };
                });
                return JSON.stringify(out);
            };

            loadNativeOverrides();
            scheduleApply(350);
            setTimeout(applyOverridesToDom, 1200);
            setTimeout(applyOverridesToDom, 2500);

            try {
                var observer = new MutationObserver(function() {
                    if (!isApplying && cachedOverrides.length > 0) {
                        scheduleApply(450);
                    }
                });
                observer.observe(document.documentElement || document.body, {
                    childList: true,
                    subtree: true
                });
            } catch (e) {}
        })();
    """.trimIndent()
}
