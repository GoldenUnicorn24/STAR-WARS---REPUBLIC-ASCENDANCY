// Schreibt Antworten mit derselben Laufzeit, demselben Vokabelweg und denselben Einstellungen wie tools/npcmodel/npcmodel.cpp im Spiel. Eingabe: Stücke mit Längen, Ausgabe: eine Antwort je Block.
#include <cstdio>
#include <iostream>
#include <string>
#include <vector>
#include "llama.h"
int main(int argc, char ** argv) {
    llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr); llama_backend_init(); const float temp = argc > 2 ? atof(argv[2]) : 0.5f; const int threads = argc > 3 ? atoi(argv[3]) : 2;
    auto mp = llama_model_default_params(); auto * model = llama_model_load_from_file(argv[1], mp); if (!model) { fprintf(stderr, "Modell laesst sich nicht laden\n"); return 2; }
    auto cp = llama_context_default_params(); cp.n_ctx = 768; cp.n_batch = cp.n_ubatch = 256; cp.n_threads = cp.n_threads_batch = threads; auto * ctx = llama_init_from_model(model, cp); const auto * vocab = llama_model_get_vocab(model);
    int n; int64_t read = 0, wrote = 0, tr = 0, tw = 0;
    while (std::cin >> n) { std::vector<llama_token> t; unsigned seed; std::cin >> seed;
        for (int i = 0; i < n; i++) { size_t len; std::cin >> len; std::cin.get(); std::string s(len, 0); std::cin.read(&s[0], len); std::vector<llama_token> x(len + 8); int k = llama_tokenize(vocab, s.data(), (int) len, x.data(), (int) x.size(), i == 0, i % 2 == 0); t.insert(t.end(), x.begin(), x.begin() + k); }
        llama_memory_clear(llama_get_memory(ctx), true); int64_t a = llama_time_us();
        for (size_t at = 0; at < t.size(); at += 256) llama_decode(ctx, llama_batch_get_one(t.data() + at, (int) std::min<size_t>(256, t.size() - at)));
        int64_t b = llama_time_us(); auto * c = llama_sampler_chain_init(llama_sampler_chain_default_params());
        llama_sampler_chain_add(c, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.1f, 0, 0));
        if (temp <= 0) llama_sampler_chain_add(c, llama_sampler_init_greedy());
        else { llama_sampler_chain_add(c, llama_sampler_init_top_k(40)); llama_sampler_chain_add(c, llama_sampler_init_top_p(0.9f, 1)); llama_sampler_chain_add(c, llama_sampler_init_temp(temp)); llama_sampler_chain_add(c, llama_sampler_init_dist(seed)); }
        std::string out; for (int i = 0; i < 60; i++) { auto k = llama_sampler_sample(c, ctx, -1); if (llama_vocab_is_eog(vocab, k)) break; char p[256]; int m = llama_token_to_piece(vocab, k, p, 256, 0, false); if (m > 0) out.append(p, m); wrote++; if (llama_decode(ctx, llama_batch_get_one(&k, 1))) break; }
        llama_sampler_free(c); read += t.size(); tr += b - a; tw += llama_time_us() - b; std::cout << out.size() << "\n" << out << "\n" << std::flush; }
    fprintf(stderr, "gelesen %lld in %.1f s, geschrieben %lld in %.1f s\n", (long long) read, tr / 1e6, (long long) wrote, tw / 1e6);
}
