package com.qicard.docstore;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class DocstoreApplication {
	public static void main(String[] args) {
		System.out.println(">>> BUILD MARKER 2026-11-10-A");
		SpringApplication.run(DocstoreApplication.class, args);
	}
}
