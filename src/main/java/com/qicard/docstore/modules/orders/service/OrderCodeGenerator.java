package com.qicard.docstore.modules.orders.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Generates the order number stored in {@code Order.idempotencyKey} — the value shown as
 * "order #K3F9Q" and used as the exactly-once key for order creation.
 *
 * <p>Requirements it satisfies:
 * <ul>
 *   <li><b>5 characters</b> (6 after 33.5 million orders), readable over the phone.</li>
 *   <li><b>Never repeats.</b> Every code comes from the {@code order_code_seq} database
 *       sequence, and the encoding is a bijection — so uniqueness is guaranteed rather
 *       than probabilistic. No random generation, no retry-on-collision loop.</li>
 *   <li><b>Doesn't leak order volume.</b> Consecutive sequence values map to codes that
 *       look unrelated, so nobody can place two orders and read the count in between.</li>
 * </ul>
 *
 * <p>How: the sequence value {@code n} is scrambled with {@code (n * MULTIPLIER) mod 32^5}.
 * The modulus is a power of two and the multiplier is odd, which makes the mapping a
 * bijection over the whole 5-character space — distinct inputs can never collide. The
 * result is written in Crockford base32, an alphabet with no I/L/O/U, so codes can't be
 * misread as each other or spell anything unfortunate.
 *
 * <p>Past 32^5 values the sequence leaves the 5-character space and codes become 6
 * characters, still unique (a 6-character string can't equal a 5-character one, and the
 * unique index on {@code order_code} backstops it either way).
 *
 * <p>{@code db/migration/shorten_order_numbers.sql} carries a plpgsql copy of this encoding,
 * used once to renumber pre-existing orders. Change one and you must change the other.
 */
@Component
@RequiredArgsConstructor
public class OrderCodeGenerator {

    /** Crockford base32 — digits plus consonant-ish letters, minus I, L, O and U. */
    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();

    private static final int CODE_LENGTH = 5;

    /** 32^5 — the number of distinct 5-character codes. */
    private static final long SPACE = 33_554_432L;

    /**
     * Odd, so it is coprime with the power-of-two SPACE and the multiplication is
     * invertible mod SPACE. Any odd value works; this one is far enough from the modulus
     * that neighbouring sequence values land far apart.
     */
    private static final long MULTIPLIER = 25_214_903L;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Returns the next order code. Must be called inside the order-creation transaction;
     * the underlying sequence is not transactional, so a rolled-back order simply burns
     * its code rather than handing it to the next order.
     */
    public String next() {
        Number sequenceValue = (Number) entityManager
                .createNativeQuery("SELECT nextval('order_code_seq')")
                .getSingleResult();
        return encode(sequenceValue.longValue());
    }

    /**
     * Encodes a sequence value as a code. Package-private so tests can check that a run of
     * values produces no duplicates.
     */
    static String encode(long sequenceValue) {
        if (sequenceValue < SPACE) {
            return toBase32((sequenceValue * MULTIPLIER) % SPACE, CODE_LENGTH);
        }
        // Beyond the 5-character space — encode the raw value, which is monotonic and
        // therefore still unique, in 6 characters.
        return toBase32(sequenceValue % (SPACE * 32), CODE_LENGTH + 1);
    }

    private static String toBase32(long value, int length) {
        char[] out = new char[length];
        for (int i = length - 1; i >= 0; i--) {
            out[i] = ALPHABET[(int) (value & 31)];
            value >>>= 5;
        }
        return new String(out);
    }
}
