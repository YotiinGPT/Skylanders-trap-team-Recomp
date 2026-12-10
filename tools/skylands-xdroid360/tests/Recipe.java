// SPDX-License-Identifier: MIT
package com.udarmolota.xdroid360;
// Host-only stub for the one exception Xiso references; never packaged.
final class Recipe {
    static final class Failure extends Exception {
        final String code;
        Failure(String code, String detail) { super(detail); this.code = code; }
    }
}
