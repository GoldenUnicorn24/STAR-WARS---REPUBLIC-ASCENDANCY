// Lässt ein größeres, frei lizenziertes Modell am Rechner Beispielantworten schreiben, acht auf einmal. Wird nur für Trainingsdaten gebraucht, nie im Spiel.
// Aufruf: lehrer <modell> <temperatur>. Eingabe: gemeinsamer Vorspann (Zahl der Stücke, Stücke), dann je Frage: Startwert, Zahl der Stücke, Stücke. Ausgabe je Frage: Länge, Text.
#include <iostream>
#include <string>
#include <vector>
#include "llama.h"
static const llama_vocab * vocab;
static std::vector<llama_token> lies(bool erst) { int n; std::cin >> n; std::vector<llama_token> t; for (int i = 0; i < n; i++) { size_t len; std::cin >> len; std::cin.get(); std::string s(len, 0); std::cin.read(&s[0], len); std::vector<llama_token> x(len + 8); int k = llama_tokenize(vocab, s.data(), (int) len, x.data(), (int) x.size(), erst && i == 0, i % 2 == 0); t.insert(t.end(), x.begin(), x.begin() + k); } return t; }
int main(int, char ** argv) {
    const int B = 8; llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr); llama_backend_init(); auto * model = llama_model_load_from_file(argv[1], llama_model_default_params()); if (!model) return 2; const float temp = atof(argv[2]);
    auto cp = llama_context_default_params(); cp.n_ctx = 4096; cp.n_batch = cp.n_ubatch = 512; cp.n_seq_max = B + 1; cp.kv_unified = true; cp.n_threads = cp.n_threads_batch = 2; auto * ctx = llama_init_from_model(model, cp); vocab = llama_model_get_vocab(model); auto mem = llama_get_memory(ctx);
    llama_batch b = llama_batch_init(1024, 0, 1); auto dazu = [&](llama_token t, int pos, int seq, bool l) { int i = b.n_tokens++; b.token[i] = t; b.pos[i] = pos; b.n_seq_id[i] = 1; b.seq_id[i][0] = seq; b.logits[i] = l; return i; };
    auto vor = lies(true); b.n_tokens = 0; for (size_t i = 0; i < vor.size(); i++) dazu(vor[i], i, 0, false); if (llama_decode(ctx, b)) return 3;
    unsigned seed; bool mehr = (bool) (std::cin >> seed);
    while (mehr) { std::vector<std::vector<llama_token>> f; std::vector<unsigned> s; while (mehr && (int) f.size() < B) { s.push_back(seed); f.push_back(lies(false)); mehr = (bool) (std::cin >> seed); }
        const int n = f.size(); std::vector<std::string> out(n); std::vector<int> pos(n), wo(n), zahl(n, 0); std::vector<bool> fertig(n, false); std::vector<llama_sampler *> c(n); b.n_tokens = 0;
        for (int j = 0; j < n; j++) { llama_memory_seq_rm(mem, j + 1, -1, -1); llama_memory_seq_cp(mem, 0, j + 1, -1, -1); pos[j] = vor.size(); for (size_t i = 0; i < f[j].size(); i++) wo[j] = dazu(f[j][i], pos[j]++, j + 1, i + 1 == f[j].size());
            c[j] = llama_sampler_chain_init(llama_sampler_chain_default_params()); llama_sampler_chain_add(c[j], llama_sampler_init_top_k(30)); llama_sampler_chain_add(c[j], llama_sampler_init_top_p(0.9f, 1)); llama_sampler_chain_add(c[j], llama_sampler_init_temp(temp)); llama_sampler_chain_add(c[j], llama_sampler_init_dist(s[j])); }
        while (b.n_tokens) { if (llama_decode(ctx, b)) return 4; std::vector<llama_token> neu(n, -1);
            for (int j = 0; j < n; j++) if (!fertig[j]) { auto k = llama_sampler_sample(c[j], ctx, wo[j]); if (llama_vocab_is_eog(vocab, k) || ++zahl[j] > 48) { fertig[j] = true; continue; } char p[256]; int q = llama_token_to_piece(vocab, k, p, 256, 0, false); if (q > 0) out[j].append(p, q); if (out[j].find('\n') != std::string::npos && zahl[j] > 2) { fertig[j] = true; continue; } neu[j] = k; }
            b.n_tokens = 0; for (int j = 0; j < n; j++) if (neu[j] >= 0) wo[j] = dazu(neu[j], pos[j]++, j + 1, true); }
        for (int j = 0; j < n; j++) { std::cout << out[j].size() << "\n" << out[j] << "\n"; llama_sampler_free(c[j]); } std::cout << std::flush; } }
