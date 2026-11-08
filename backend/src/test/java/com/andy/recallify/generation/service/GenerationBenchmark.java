package com.andy.recallify.generation.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Times real Gemini MCQ generation with batches run concurrently vs sequentially.
 * Calls the live API (costs tokens), so it only runs when asked:
 *
 *   GEMINI_API_KEY=... ./mvnw test -Dtest=GenerationBenchmark -Dbenchmark=true [-Druns=3] [-Dcount=20]
 */
@EnabledIfSystemProperty(named = "benchmark", matches = "true")
class GenerationBenchmark {

    @Test
    void concurrentVsSequential() throws Exception {
        String apiKey = System.getenv("GEMINI_API_KEY");
        int runs = Integer.getInteger("runs", 3);
        long count = Long.getLong("count", 20L);
        String text;
        try (PDDocument doc = Loader.loadPDF(new File("benchmarks/sample.pdf"))) {
            text = new PDFTextStripper().getText(doc);
        }

        GeminiService service = new GeminiService(apiKey, 10, 2, 20);
        List<Double> concurrent = new ArrayList<>();
        List<Double> sequential = new ArrayList<>();
        // Alternate modes so API-side drift affects both equally.
        for (int i = 0; i < runs; i++) {
            concurrent.add(time(service, true, text, count));
            sequential.add(time(service, false, text, count));
        }

        System.out.printf("%n=== %d MCQs, %d chars of PDF text, %d runs each ===%n", count, text.length(), runs);
        print("concurrent", concurrent);
        print("sequential", sequential);
    }

    private static double time(GeminiService service, boolean parallel, String text, long count) {
        service.parallelBatches = parallel;
        long start = System.nanoTime();
        try {
            service.generateMcqs(text, count, "normal", "benchmark@example.com");
        } catch (Exception e) {
            System.out.println((parallel ? "concurrent" : "sequential") + " run failed: " + e.getMessage());
            return Double.NaN;
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        System.out.printf("%s: %.1f s%n", parallel ? "concurrent" : "sequential", seconds);
        return seconds;
    }

    private static void print(String label, List<Double> times) {
        var ok = times.stream().filter(t -> !t.isNaN()).mapToDouble(Double::doubleValue).sorted().toArray();
        if (ok.length == 0) {
            System.out.printf("%-10s all runs failed%n", label);
            return;
        }
        double avg = java.util.Arrays.stream(ok).average().orElse(Double.NaN);
        System.out.printf("%-10s avg %.1f s | min %.1f | max %.1f | ok %d/%d%n",
                label, avg, ok[0], ok[ok.length - 1], ok.length, times.size());
    }
}
