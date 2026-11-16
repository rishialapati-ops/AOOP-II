import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

final class Money {
    private final long amountInPaise;
    private final String currency;

    public Money(long amountInPaise, String currency) {
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Currency cannot be null or empty.");
        }
        this.amountInPaise = amountInPaise;
        this.currency = currency.toUpperCase();
    }

    public static Money ofRupees(double rupees, String currency) {
        return new Money(Math.round(rupees * 100), currency);
    }

    public Money add(Money other) {
        validateSameCurrency(other);
        return new Money(this.amountInPaise + other.amountInPaise, this.currency);
    }

    public Money subtract(Money other) {
        validateSameCurrency(other);
        return new Money(this.amountInPaise - other.amountInPaise, this.currency);
    }

    public boolean isPositive() {
        return this.amountInPaise > 0;
    }

    public long getAmountInPaise() {
        return amountInPaise;
    }

    public String getCurrency() {
        return currency;
    }

    private void validateSameCurrency(Money other) {
        if (other == null || !this.currency.equals(other.currency)) {
            throw new IllegalArgumentException("Currency mismatch: " + this.currency + " vs " + (other != null ? other.currency : "null"));
        }
    }

    @Override
    public String toString() {
        return String.format("%s %.2f", currency, amountInPaise / 100.0);
    }
}

enum AccountStatus {
    ACTIVE,
    FROZEN,
    CLOSED
}

final class LedgerEntry {
    private final String transactionId;
    private final String transactionType;
    private final Money amount;
    private final String timestamp;

    public LedgerEntry(String transactionType, Money amount) {
        this.transactionId = UUID.randomUUID().toString();
        this.transactionType = transactionType;
        this.amount = amount;
        this.timestamp = Instant.now().toString();
    }

    public String getTransactionId() { return transactionId; }
    public String getTransactionType() { return transactionType; }
    public Money getAmount() { return amount; }
    public String getTimestamp() { return timestamp; }

    @Override
    public String toString() {
        return String.format("[%s] %s | %s | ID: %s", timestamp, transactionType, amount, transactionId);
    }
}

class BankAccount {
    private final String accountNumber;
    private Money balance;
    private final Money overdraftLimit;
    private AccountStatus status;
    private final List<LedgerEntry> ledger = new ArrayList<>();

    public BankAccount(String accountNumber, Money initialBalance, Money overdraftLimit) {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException("Account number is required.");
        }
        if (initialBalance.getAmountInPaise() < 0) {
            throw new IllegalArgumentException("Initial balance cannot be negative.");
        }
        this.accountNumber = accountNumber;
        this.balance = initialBalance;
        this.overdraftLimit = overdraftLimit;
        this.status = AccountStatus.ACTIVE;

        if (initialBalance.isPositive()) {
            ledger.add(new LedgerEntry("OPENING_BALANCE", initialBalance));
        }
    }

    public void deposit(Money amount) {
        if (amount == null || !amount.isPositive()) {
            throw new IllegalArgumentException("Deposit amount must be strictly positive.");
        }
        if (status == AccountStatus.CLOSED) {
            throw new IllegalStateException("Cannot deposit into a CLOSED account.");
        }
        this.balance = this.balance.add(amount);
        this.ledger.add(new LedgerEntry("DEPOSIT", amount));
    }

    public void withdraw(Money amount) {
        if (amount == null || !amount.isPositive()) {
            throw new IllegalArgumentException("Withdrawal amount must be strictly positive.");
        }
        if (status != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Withdrawals are only allowed on ACTIVE accounts. Current status: " + status);
        }
        Money projectedBalance = this.balance.subtract(amount);
        if (projectedBalance.getAmountInPaise() < -overdraftLimit.getAmountInPaise()) {
            throw new IllegalStateException("Withdrawal exceeds permitted overdraft limit of " + overdraftLimit);
        }
        this.balance = projectedBalance;
        this.ledger.add(new LedgerEntry("WITHDRAWAL", amount));
    }

    public void freeze() {
        if (status == AccountStatus.CLOSED) {
            throw new IllegalStateException("Cannot freeze a CLOSED account.");
        }
        this.status = AccountStatus.FROZEN;
    }

    public void unfreeze() {
        if (status != AccountStatus.FROZEN) {
            throw new IllegalStateException("Only FROZEN accounts can be unfrozen.");
        }
        this.status = AccountStatus.ACTIVE;
    }

    public void close() {
        if (balance.getAmountInPaise() != 0) {
            throw new IllegalStateException("Account balance must be zero before closing. Current balance: " + balance);
        }
        this.status = AccountStatus.CLOSED;
    }

    public String getAccountNumber() { return accountNumber; }
    public Money getBalance() { return balance; }
    public AccountStatus getStatus() { return status; }
    public List<LedgerEntry> getLedger() { return Collections.unmodifiableList(ledger); }
}

class FundTransfer {
    private final String transferId;
    private final BankAccount source;
    private final BankAccount destination;
    private final Money amount;

    public FundTransfer(BankAccount source, BankAccount destination, Money amount) {
        this.transferId = UUID.randomUUID().toString();
        this.source = source;
        this.destination = destination;
        this.amount = amount;
    }

    public void transfer(boolean simulateFailure) {
        if (source.getAccountNumber().equals(destination.getAccountNumber())) {
            throw new IllegalArgumentException("Source and destination accounts must be different.");
        }

        source.withdraw(amount);

        try {
            if (simulateFailure) {
                throw new RuntimeException("System crash occurred before crediting destination!");
            }
            destination.deposit(amount);
            System.out.println("Transfer " + transferId + " COMPLETED: " + amount);
        } catch (Exception e) {
            source.deposit(amount);
            System.out.println("Transfer " + transferId + " FAILED (" + e.getMessage() + "). Rolled back " + amount + " to " + source.getAccountNumber());
        }
    }
}

public class Main {
    public static void main(String[] args) {
        BankAccount accA = new BankAccount("ACC-101", Money.ofRupees(10000, "INR"), Money.ofRupees(2000, "INR"));
        BankAccount accB = new BankAccount("ACC-102", Money.ofRupees(5000, "INR"), Money.ofRupees(1000, "INR"));

        accA.deposit(Money.ofRupees(2000, "INR"));
        accA.withdraw(Money.ofRupees(1000, "INR"));
        System.out.println("Account A Balance: " + accA.getBalance());

        try {
            accA.deposit(Money.ofRupees(-500, "INR"));
        } catch (IllegalArgumentException e) {
            System.out.println("Blocked invalid deposit: " + e.getMessage());
        }

        try {
            accA.withdraw(Money.ofRupees(15000, "INR"));
        } catch (IllegalStateException e) {
            System.out.println("Blocked overdraft: " + e.getMessage());
        }

        accA.freeze();
        try {
            accA.withdraw(Money.ofRupees(500, "INR"));
        } catch (IllegalStateException e) {
            System.out.println("Blocked frozen withdrawal: " + e.getMessage());
        }
        accA.unfreeze();

        FundTransfer failedTransfer = new FundTransfer(accA, accB, Money.ofRupees(5000, "INR"));
        failedTransfer.transfer(true);
        System.out.println("After failed transfer -> Acc A: " + accA.getBalance() + ", Acc B: " + accB.getBalance());

        FundTransfer successTransfer = new FundTransfer(accA, accB, Money.ofRupees(5000, "INR"));
        successTransfer.transfer(false);
        System.out.println("After successful transfer -> Acc A: " + accA.getBalance() + ", Acc B: " + accB.getBalance());

        System.out.println("\n--- Account A Ledger ---");
        accA.getLedger().forEach(System.out::println);
    }
}