package com.example;

import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.DefaultGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;
import org.web3j.tx.response.TransactionReceiptProcessor;

import java.math.BigInteger;
import java.util.Collections;
import java.util.List;

public class App {
    public static void main(String[] args) throws Exception {
        System.out.println("🚀 Starting Web3 application...");

        // Read environment variables
        String infuraUrl = System.getenv("INFURA_URL");
        String metaMaskPrivateKey = System.getenv("PRIVATE_KEY");
        String contractBytecode = System.getenv("CONTRACT_BYTECODE");

        // Initialize Web3j connection
        Web3j web3j = Web3j.build(new HttpService(infuraUrl));
        Credentials credentials = Credentials.create(metaMaskPrivateKey);

        // Get the network chain ID
        long chainId = web3j.ethChainId()
                .send()
                .getChainId().longValue();

        // Create transaction manager with chain ID
        TransactionManager txManager = new RawTransactionManager(web3j, credentials, chainId);
        DefaultGasProvider gasProvider = new DefaultGasProvider();

        System.out.println("⏳ Preparing to deploy contract to Sepolia...");

        // Encode constructor arguments
        List<Type> constructorArgs = List.of(new Utf8String("Hello from Java!"));
        String encodedConstructor = FunctionEncoder.encodeConstructor(constructorArgs);
        String fullBytecode = contractBytecode + encodedConstructor;

        // Send deployment transaction
        EthSendTransaction sendTxResult = txManager.sendTransaction(
                gasProvider.getGasPrice(),
                gasProvider.getGasLimit(),
                "", // Empty recipient address = contract creation
                fullBytecode,
                BigInteger.ZERO
        );

        if (sendTxResult.hasError()) {
            throw new RuntimeException("Error sending transaction: " + sendTxResult.getError().getMessage());
        }

        String txHash = sendTxResult.getTransactionHash();
        System.out.println("📦 Transaction sent to network! Hash: " + txHash);
        System.out.println("⏳ Waiting for block confirmation (may take 15-30 seconds)...");

        // Wait for transaction receipt
        TransactionReceiptProcessor receiptProcessor = new PollingTransactionReceiptProcessor(web3j, 1000, 40);
        TransactionReceipt txReceipt = receiptProcessor.waitForTransactionReceipt(txHash);

        // Get deployed contract address
        String contractAddress = txReceipt.getContractAddress();
        if (contractAddress == null || contractAddress.isEmpty()) {
            throw new RuntimeException("Transaction executed but contract address is empty. Check bytecode.");
        }

        System.out.println("✅ Contract successfully deployed!");
        System.out.println("📌 Contract address: " + contractAddress);

        // -------------------------------------------------------------
        // READING DATA (Calling greet() without gas cost)
        // -------------------------------------------------------------
        System.out.println("📖 Querying greet() function...");

        // Prepare function call
        Function greetFunction = new Function(
                "greet",
                Collections.emptyList(),
                List.of(new TypeReference<Utf8String>() {})
        );

        String encodedGreet = FunctionEncoder.encode(greetFunction);

        // Execute read-only call
        EthCall response = web3j.ethCall(
                Transaction.createEthCallTransaction(
                        credentials.getAddress(),
                        contractAddress,
                        encodedGreet
                ),
                DefaultBlockParameterName.LATEST
        ).send();

        // Decode response
        List<Type> result = FunctionReturnDecoder.decode(
                response.getValue(),
                greetFunction.getOutputParameters()
        );

        if (!result.isEmpty()) {
            String greeting = result.getFirst().getValue().toString();
            System.out.println("🎉 greet() result: " + greeting);
        } else {
            System.out.println("❌ Failed to get response. Check if function name matches the contract.");
        }

        // Clean up
        web3j.shutdown();
        System.out.println("🏁 Work completed successfully!");
    }
}