package com.safeai.wallet;

import com.safeai.wallet.error.InsufficientFundsException;
import com.safeai.wallet.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Many threads move money around at the same time. Afterwards no money has appeared or
 * disappeared (the total is unchanged) and no balance is negative.
 */
class ConcurrentTransferTest extends ApiTestSupport {

    private static final int ACCOUNTS = 5;
    private static final long STARTING_BALANCE = 10_000;
    private static final int THREADS = 16;
    private static final int TRANSFERS_PER_THREAD = 200;

    @Autowired
    private WalletService wallet;

    @Test
    void randomConcurrentTransfersConserveMoney() throws Exception {
        long[] ids = new long[ACCOUNTS];
        for (int i = 0; i < ACCOUNTS; i++) {
            ids[i] = createAccount("acct-" + i, STARTING_BALANCE);
        }
        long totalBefore = total(ids);

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        ConcurrentLinkedQueue<Throwable> unexpected = new ConcurrentLinkedQueue<>();

        runConcurrently(() -> {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            for (int n = 0; n < TRANSFERS_PER_THREAD; n++) {
                int from = random.nextInt(ACCOUNTS);
                int to = (from + 1 + random.nextInt(ACCOUNTS - 1)) % ACCOUNTS; // always a different account
                long amount = 1 + random.nextInt(4_000); // large enough that some transfers get refused
                try {
                    wallet.transfer(ids[from], ids[to], amount);
                    succeeded.incrementAndGet();
                } catch (InsufficientFundsException e) {
                    refused.incrementAndGet();
                } catch (Throwable t) {
                    unexpected.add(t);
                }
            }
        });

        assertThat(unexpected).as("unexpected errors (deadlocks, lock timeouts...)").isEmpty();
        assertThat(succeeded.get() + refused.get()).isEqualTo(THREADS * TRANSFERS_PER_THREAD);
        assertThat(succeeded.get()).as("some transfers should go through").isPositive();
        assertThat(total(ids)).as("total money in the system").isEqualTo(totalBefore);
        for (long id : ids) {
            assertThat(balance(id)).as("balance of account %d", id).isGreaterThanOrEqualTo(0);
        }
    }

    @Test
    void opposingTransfersBetweenTwoAccountsDoNotDeadlock() throws Exception {
        long a = createAccount("a", 50_000);
        long b = createAccount("b", 50_000);
        ConcurrentLinkedQueue<Throwable> unexpected = new ConcurrentLinkedQueue<>();
        AtomicInteger thread = new AtomicInteger();

        runConcurrently(() -> {
            boolean aToB = thread.getAndIncrement() % 2 == 0; // half the threads go A->B, half B->A
            for (int n = 0; n < TRANSFERS_PER_THREAD; n++) {
                try {
                    if (aToB) {
                        wallet.transfer(a, b, 7);
                    } else {
                        wallet.transfer(b, a, 7);
                    }
                } catch (InsufficientFundsException ignored) {
                    // fine, nothing moved
                } catch (Throwable t) {
                    unexpected.add(t);
                }
            }
        });

        assertThat(unexpected).isEmpty();
        assertThat(balance(a) + balance(b)).isEqualTo(100_000);
    }

    private long total(long[] ids) {
        long sum = 0;
        for (long id : ids) {
            sum += balance(id);
        }
        return sum;
    }

    /** Runs the task on THREADS threads, all released at the same moment. */
    private static void runConcurrently(Runnable task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            futures.add(pool.submit(() -> {
                start.await();
                task.run();
                return null;
            }));
        }
        start.countDown();
        for (var future : futures) {
            future.get(2, TimeUnit.MINUTES);
        }
        pool.shutdown();
    }
}
