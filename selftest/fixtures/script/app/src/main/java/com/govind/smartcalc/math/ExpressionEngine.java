package com.govind.smartcalc.math;

public final class ExpressionEngine {
    private String input;
    private int index;

    public double evaluate(String expression) {
        if (expression == null || expression.trim().isEmpty()) throw new IllegalArgumentException("Enter a calculation");
        input = expression.replace('×', '*').replace('÷', '/').replace('−', '-').replace("π", "pi");
        index = 0;
        double value = parseExpression();
        skipSpaces();
        if (index != input.length()) throw error("Unexpected '" + input.charAt(index) + "'");
        if (Double.isNaN(value) || Double.isInfinite(value)) throw new IllegalArgumentException("Result is outside the supported range");
        return value;
    }

    private double parseExpression() {
        double value = parseTerm();
        while (true) {
            if (consume('+')) value += parseTerm();
            else if (consume('-')) value -= parseTerm();
            else return value;
        }
    }

    private double parseTerm() {
        double value = parseUnary();
        while (true) {
            if (consume('*')) value *= parseUnary();
            else if (consume('/')) {
                double divisor = parseUnary();
                if (Math.abs(divisor) < 1e-15) throw new IllegalArgumentException("Cannot divide by zero");
                value /= divisor;
            } else return value;
        }
    }

    private double parsePower() {
        double base = parsePostfix();
        if (consume('^')) return Math.pow(base, parseUnary());
        return base;
    }

    private double parseUnary() {
        if (consume('+')) return parseUnary();
        if (consume('-')) return -parseUnary();
        return parsePower();
    }

    private double parsePostfix() {
        double value = parsePrimary();
        while (true) {
            if (consume('%')) value /= 100d;
            else if (consume('!')) value = factorial(value);
            else return value;
        }
    }

    private double parsePrimary() {
        skipSpaces();
        if (consume('(')) {
            double value = parseExpression();
            if (!consume(')')) throw error("Missing closing bracket");
            return value;
        }
        if (index < input.length() && (Character.isDigit(input.charAt(index)) || input.charAt(index) == '.')) return parseNumber();
        if (index < input.length() && Character.isLetter(input.charAt(index))) {
            String name = parseName();
            if ("pi".equals(name)) return Math.PI;
            if ("e".equals(name)) return Math.E;
            if (!consume('(')) throw error("Use brackets after " + name);
            double value = parseExpression();
            if (!consume(')')) throw error("Missing closing bracket");
            if ("sin".equals(name)) return Math.sin(Math.toRadians(value));
            if ("cos".equals(name)) return Math.cos(Math.toRadians(value));
            if ("tan".equals(name)) return Math.tan(Math.toRadians(value));
            if ("asin".equals(name)) return Math.toDegrees(Math.asin(value));
            if ("acos".equals(name)) return Math.toDegrees(Math.acos(value));
            if ("atan".equals(name)) return Math.toDegrees(Math.atan(value));
            if ("sqrt".equals(name)) {
                if (value < 0) throw new IllegalArgumentException("Square root needs a non-negative number");
                return Math.sqrt(value);
            }
            if ("log".equals(name)) {
                if (value <= 0) throw new IllegalArgumentException("Log needs a positive number");
                return Math.log10(value);
            }
            if ("ln".equals(name)) {
                if (value <= 0) throw new IllegalArgumentException("Natural log needs a positive number");
                return Math.log(value);
            }
            if ("abs".equals(name)) return Math.abs(value);
            throw error("Unknown function " + name);
        }
        throw error("Number expected");
    }

    private double parseNumber() {
        int start = index;
        boolean exponent = false;
        while (index < input.length()) {
            char c = input.charAt(index);
            if (Character.isDigit(c) || c == '.') index++;
            else if ((c == 'e' || c == 'E') && !exponent) {
                exponent = true;
                index++;
                if (index < input.length() && (input.charAt(index) == '+' || input.charAt(index) == '-')) index++;
            } else break;
        }
        try { return Double.parseDouble(input.substring(start, index)); }
        catch (NumberFormatException error) { throw error("Invalid number"); }
    }

    private String parseName() {
        int start = index;
        while (index < input.length() && Character.isLetter(input.charAt(index))) index++;
        return input.substring(start, index).toLowerCase();
    }

    private double factorial(double value) {
        if (value < 0 || value != Math.floor(value)) throw new IllegalArgumentException("Factorial needs a whole non-negative number");
        if (value > 170) throw new IllegalArgumentException("Factorial is too large");
        double result = 1;
        for (int i = 2; i <= (int) value; i++) result *= i;
        return result;
    }

    private boolean consume(char wanted) {
        skipSpaces();
        if (index < input.length() && input.charAt(index) == wanted) { index++; return true; }
        return false;
    }

    private void skipSpaces() { while (index < input.length() && Character.isWhitespace(input.charAt(index))) index++; }
    private IllegalArgumentException error(String message) { return new IllegalArgumentException(message + " near position " + (index + 1)); }
}
