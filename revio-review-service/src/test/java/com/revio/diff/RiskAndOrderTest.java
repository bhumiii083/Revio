package com.revio.diff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class RiskAndOrderTest {

    private static ParsedDiff.File file(String path, int add, int del) {
        ParsedDiff.File f = new ParsedDiff.File();
        f.path = path;
        f.additions = add;
        f.deletions = del;
        return f;
    }

    private static ParsedDiff.Hunk hunk(String content) {
        ParsedDiff.Hunk h = new ParsedDiff.Hunk();
        h.content = content;
        h.changedLines = (int) content.lines().filter(l -> l.startsWith("+") || l.startsWith("-")).count();
        return h;
    }

    @Test
    void authCodeOutranksDocsAndTests() {
        int auth = RiskScorer.scoreFileBase(file("src/main/java/com/x/security/JwtService.java", 10, 2)).score();
        int doc = RiskScorer.scoreFileBase(file("docs/guide.md", 10, 2)).score();
        int test = RiskScorer.scoreFileBase(file("src/test/java/com/x/FooTest.java", 10, 2)).score();
        assertTrue(auth > test);
        assertTrue(test >= doc);
        assertTrue(auth >= 45);
    }

    @Test
    void contentSignalsRaiseHunkRisk() {
        ParsedDiff.File f = file("src/Service.java", 5, 0);
        int plain = RiskScorer.scoreHunk(f, hunk("+int a = 1;")).score();
        RiskScorer.Risk risky = RiskScorer.scoreHunk(f,
                hunk("+Runtime.getRuntime().exec(cmd);\n+String q = \"select * from t where id=\" + id;"));
        assertTrue(risky.score() >= plain + 40);
        assertTrue(risky.reasons().contains("executes code or processes"));
        assertTrue(risky.reasons().contains("possible SQL string concatenation"));
    }

    @Test
    void scoresAreClamped() {
        ParsedDiff.File f = file("src/auth/payment/login/Secret.java", 500, 500);
        int s = RiskScorer.scoreHunk(f,
                hunk("+password=1\n+eval(x)\n+permitAll()\n+catch (Exception e)\n+TODO\n+synchronized")).score();
        assertEquals(100, s);
    }

    @Test
    void dependenciesComeBeforeDependentsForJava() {
        List<DependencyOrderer.Item> items = List.of(
                new DependencyOrderer.Item("a/Controller.java", ParsedDiff.ChangeType.MODIFIED, 90,
                        "private final OrderService service;"),
                new DependencyOrderer.Item("a/OrderService.java", ParsedDiff.ChangeType.MODIFIED, 20,
                        "class OrderService { OrderRepository repo; }"),
                new DependencyOrderer.Item("a/OrderRepository.java", ParsedDiff.ChangeType.ADDED, 10,
                        "interface OrderRepository {}"));
        List<Integer> order = DependencyOrderer.dependencyOrder(items);
        assertEquals(List.of(2, 1, 0), order);
        // risk order would put the controller first
        assertEquals(0, (int) DependencyOrderer.riskOrder(items).get(0));
        assertEquals(0, (int) DependencyOrderer.alphabeticalOrder(items).get(0));
    }

    @Test
    void jsImportsAreResolvedAndPackageImportsIgnored() {
        List<DependencyOrderer.Item> items = List.of(
                new DependencyOrderer.Item("src/App.tsx", ParsedDiff.ChangeType.MODIFIED, 50,
                        "import api from './api/client';\nimport React from 'react';"),
                new DependencyOrderer.Item("src/api/client.ts", ParsedDiff.ChangeType.MODIFIED, 10, "export const x = 1;"));
        assertEquals(List.of(1, 0), DependencyOrderer.dependencyOrder(items));
    }

    @Test
    void cyclesDoNotLoopForever() {
        List<DependencyOrderer.Item> items = List.of(
                new DependencyOrderer.Item("A.java", ParsedDiff.ChangeType.MODIFIED, 10, "BClass b; class AClass{}"),
                new DependencyOrderer.Item("BClass.java", ParsedDiff.ChangeType.MODIFIED, 30, "AClass a;"));
        List<Integer> order = DependencyOrderer.dependencyOrder(items);
        assertEquals(2, order.size());
        assertTrue(order.contains(0) && order.contains(1));
    }

    @Test
    void independentFilesFallBackToRiskOrder() {
        List<DependencyOrderer.Item> items = List.of(
                new DependencyOrderer.Item("docs/a.md", ParsedDiff.ChangeType.MODIFIED, 5, "text"),
                new DependencyOrderer.Item("pom.xml", ParsedDiff.ChangeType.MODIFIED, 60, "<dep/>"));
        assertEquals(List.of(1, 0), DependencyOrderer.dependencyOrder(items));
    }
}
