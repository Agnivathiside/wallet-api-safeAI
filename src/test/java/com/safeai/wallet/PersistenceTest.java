package com.safeai.wallet;

import com.safeai.wallet.service.WalletService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the app on a file database, moves money, shuts the app down, starts it again on the
 * same file and checks the balances are still there.
 */
class PersistenceTest {

    @TempDir
    Path dataDir;

    @Test
    void balancesSurviveARestart() {
        long alice;
        long bob;
        try (ConfigurableApplicationContext app = startApp()) {
            WalletService wallet = app.getBean(WalletService.class);
            alice = wallet.createAccount("alice").getId();
            bob = wallet.createAccount("bob").getId();
            wallet.deposit(alice, 10_000);
            wallet.transfer(alice, bob, 4_000);
        }

        try (ConfigurableApplicationContext app = startApp()) {
            WalletService wallet = app.getBean(WalletService.class);
            assertThat(wallet.getAccount(alice).getBalancePaise()).isEqualTo(6_000);
            assertThat(wallet.getAccount(bob).getBalancePaise()).isEqualTo(4_000);
        }
    }

    private ConfigurableApplicationContext startApp() {
        String url = "jdbc:h2:file:" + dataDir.resolve("wallet").toAbsolutePath() + ";LOCK_TIMEOUT=10000;WRITE_DELAY=0";
        // Command-line args win over src/test/resources/application.properties (the in-memory DB).
        return new SpringApplicationBuilder(WalletApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + url,
                        "--spring.jpa.hibernate.ddl-auto=update");
    }

    @Test
    void usesTheFileDatabase() {
        try (ConfigurableApplicationContext app = startApp()) {
            assertThat(app.getEnvironment().getProperty("spring.datasource.url")).startsWith("jdbc:h2:file:");
        }
    }
}
