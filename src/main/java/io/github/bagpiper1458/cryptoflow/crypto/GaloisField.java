package io.github.bagpiper1458.cryptoflow.crypto;

public final class GaloisField {

    private static final int MAX_FIELD_ELEMENT = 0xFF;
    private static final int HIGH_BIT_MASK = 0x80;
    private static final int AES_POLYNOMIAL = 0x11B;

    private GaloisField() {
    }

    /**
     * Multiplies a field element by 0x02 in GF(2^8).
     *
     * @param a the field element (0-255)
     * @return the multiplication result
     * @throws IllegalArgumentException if a is out of range
     */
    public static int xtime(int a) {
        validateElement(a);

        if ((a & HIGH_BIT_MASK) != 0) {
            return (a << 1) ^ AES_POLYNOMIAL;
        }

        return a << 1;
    }

    /**
     * Adds two elements in GF(2^8) using bitwise XOR.
     *
     * @param a the first field element (0-255)
     * @param b the second field element (0-255)
     * @return the sum of the two field elements
     * @throws IllegalArgumentException if either element is out of range
     */
    public static int add(int a, int b) {
        validateElement(a);
        validateElement(b);
        return a ^ b;
    }

    /**
     * Multiplies two elements in GF(2^8).
     *
     * @param a the first field element (0-255)
     * @param b the second field element (0-255)
     * @return the multiplication result
     * @throws IllegalArgumentException if either element is out of range
     */
    public static int multiply(int a, int b) {
        validateElement(a);
        validateElement(b);

        int result = 0;

        while (b != 0) {
            if ((b & 1) != 0) {
                result ^= a;
            }

            a = xtime(a);
            b >>= 1;
        }

        return result;
    }
    
    private static void validateElement(int value) {
        if (value < 0 || value > MAX_FIELD_ELEMENT) {
            throw new IllegalArgumentException(
                "Field element must be between 0 and "
                    + MAX_FIELD_ELEMENT
            );
        }
    }
}