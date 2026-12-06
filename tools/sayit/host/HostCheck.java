import com.gostupid.launcher.sayit.Llama;
import java.nio.file.*;

/** Loads the model through the real bridge, reads the instructions once, then asks several sentences. */
public class HostCheck {
    public static void main(String[] a) throws Exception {
        System.loadLibrary("gosay");
        Path assets = Paths.get(a[1]);
        String system = new String(Files.readAllBytes(assets.resolve("system.txt"))).trim()
            .replace("{{people}}", "maya, dad, sam, priya").replace("{{notes}}", "groceries, gift ideas, work")
            .replace("{{first_person}}", "maya").replace("{{first_note}}", "groceries");
        String grammar = new String(Files.readAllBytes(assets.resolve("grammar.gbnf")));
        Llama l = new Llama();
        long t = System.currentTimeMillis();
        long h = l.load(a[0], 4, 1536);
        System.out.println("load " + (System.currentTimeMillis() - t) + " ms, handle " + (h != 0));
        t = System.currentTimeMillis();
        String cache = Files.createTempDirectory("gosay").resolve("primed.bin").toString();
        int n = l.prime(h, "<|im_start|>system\n" + system + "<|im_end|>\n", cache);
        System.out.println("prime " + n + " tokens, " + (System.currentTimeMillis() - t) + " ms");
        t = System.currentTimeMillis();
        n = l.prime(h, "<|im_start|>system\n" + system + "<|im_end|>\n", cache);
        System.out.println("prime again from the saved copy: " + n + " tokens, " + (System.currentTimeMillis() - t) + " ms, " + (Files.size(Paths.get(cache)) >> 20) + " MB");
        t = System.currentTimeMillis();
        n = l.prime(h, "<|im_start|>system\n" + system + " <|im_end|>\n", cache);
        System.out.println("changed instructions are read afresh: " + n + " tokens, " + (System.currentTimeMillis() - t) + " ms");
        String[] asks = { "get me up at quarter to seven tomorrow", "let dad know dinner is at eight", "we need more olive oil",
            "i cant see anything its pitch black", "who won the cricket", "roast is done in an hour and a quarter" };
        for (String q : asks) {
            t = System.currentTimeMillis();
            String out = l.ask(h, "<|im_start|>user\n" + q + "<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n", grammar, 96);
            System.out.println((System.currentTimeMillis() - t) + " ms  " + q + " -> " + out);
        }
        l.free(h);
    }
}
