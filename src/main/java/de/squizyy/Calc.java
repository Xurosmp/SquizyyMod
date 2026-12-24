package de.squizyy;

/** Rechnet Ausdrücke wie "5×1,5", "√16+2k" oder "(3+4)*10%". */
public final class Calc {
    private final String s;
    private int i;
    private Calc(String s) { this.s = s; }

    /** Ergebnis oder NaN, wenn der Ausdruck unvollständig oder ungültig ist. */
    static double eval(String text) {
        Calc c = new Calc(text.replace('×', '*').replace('÷', '/').replace('−', '-').replace(',', '.'));
        try {
            double v = c.sum();
            return c.i == c.s.length() && Double.isFinite(v) ? v : Double.NaN;
        } catch (RuntimeException e) { return Double.NaN; }
    }

    private boolean eat(char ch) {
        if (i < s.length() && s.charAt(i) == ch) { i++; return true; }
        return false;
    }
    private double sum() {
        double v = product();
        while (true) {
            if (eat('+')) v += product();
            else if (eat('-')) v -= product();
            else return v;
        }
    }
    private double product() {
        double v = value();
        while (true) {
            if (eat('*')) v *= value();
            else if (eat('/')) v /= value();
            else return v;
        }
    }
    private double value() {
        if (eat('-')) return -value();
        if (eat('√')) return Math.sqrt(value());
        double v;
        if (eat('(')) {
            v = sum();
            eat(')');
        } else {
            int from = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            v = Double.parseDouble(s.substring(from, i));
        }
        while (true) {
            if (eat('k')) v *= 1e3;
            else if (eat('m')) v *= 1e6;
            else if (eat('b')) v *= 1e9;
            else if (eat('%')) v /= 100;
            else return v;
        }
    }
}
