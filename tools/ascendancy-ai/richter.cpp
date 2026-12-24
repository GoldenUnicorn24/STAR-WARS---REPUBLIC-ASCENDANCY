// Bewertet fertige Antworten mit einem größeren, frei lizenzierten Modell am Rechner. Wird nur für die Übungspaare gebraucht, nie im Spiel.
// Eingabe je Frage: Stücke mit Frage, Stücke ohne Frage (wie host.cpp), Zahl der Antworten und die Antworten. Ausgabe je Antwort: Summe der Bewertung mit und ohne Frage, Zahl der Wortteile.
#include <cmath>
#include <iostream>
#include <string>
#include <vector>
#include "llama.h"
static llama_context * ctx; static const llama_vocab * vocab; static int nv;
static std::string wort() { size_t len; std::cin >> len; std::cin.get(); std::string s(len, 0); std::cin.read(&s[0], len); return s; }
static std::vector<llama_token> tok(const std::string & s, bool erst, bool zeichen) { std::vector<llama_token> x(s.size() + 8); int k = llama_tokenize(vocab, s.data(), (int) s.size(), x.data(), (int) x.size(), erst, zeichen); x.resize(k < 0 ? 0 : k); return x; }
static std::vector<llama_token> lies() { int n; std::cin >> n; std::vector<llama_token> t; for (int i = 0; i < n; i++) { auto x = tok(wort(), i == 0, i % 2 == 0); t.insert(t.end(), x.begin(), x.end()); } return t; }
static double lp(const float * l, llama_token k) { float m = l[0]; for (int i = 1; i < nv; i++) if (l[i] > m) m = l[i]; float s = 0; for (int i = 0; i < nv; i++) s += std::exp(l[i] - m); return l[k] - m - std::log(s); }
/** Alle Antworten auf einmal, jede als eigene Folge hinter dem gemeinsamen Vorspann. */
static std::vector<llama_token> da; // was schon gerechnet ist: Die Rolle vorweg ist bei jeder Frage gleich
static std::vector<double> werte(std::vector<llama_token> & vor, std::vector<std::vector<llama_token>> & a) {
    if (vor.empty()) return std::vector<double>(a.size(), 0);
    auto mem = llama_get_memory(ctx); size_t gleich = 0; while (gleich < da.size() && gleich + 1 < vor.size() && da[gleich] == vor[gleich]) gleich++;
    for (int j = 1; j < 8; j++) llama_memory_seq_rm(mem, j, -1, -1);
    llama_memory_seq_rm(mem, 0, (int) gleich, -1); da = vor; llama_batch b = llama_batch_init(512, 0, 1); b.n_tokens = 0; std::vector<double> s(a.size(), 0);
    auto dazu = [&](llama_token t, int pos, int seq, bool l) { int i = b.n_tokens++; b.token[i] = t; b.pos[i] = pos; b.n_seq_id[i] = 1; b.seq_id[i][0] = seq; b.logits[i] = l; };
    for (size_t i = gleich; i < vor.size(); i++) dazu(vor[i], i, 0, i + 1 == vor.size());
    llama_decode(ctx, b); const float * l = llama_get_logits_ith(ctx, -1); for (size_t j = 0; j < a.size(); j++) s[j] = lp(l, a[j][0]);
    for (size_t j = 1; j < a.size(); j++) llama_memory_seq_cp(mem, 0, (int) j, -1, -1);
    b.n_tokens = 0; std::vector<std::pair<int, llama_token>> ziel; for (size_t j = 0; j < a.size(); j++) for (size_t i = 0; i + 1 < a[j].size() && b.n_tokens < 511; i++) { dazu(a[j][i], (int) (vor.size() + i), (int) j, true); ziel.push_back({(int) j, a[j][i + 1]}); }
    if (b.n_tokens) { llama_decode(ctx, b); for (size_t i = 0; i < ziel.size(); i++) s[ziel[i].first] += lp(llama_get_logits_ith(ctx, (int) i), ziel[i].second); }
    llama_batch_free(b); return s; }
int main(int, char ** argv) {
    llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr); llama_backend_init(); auto * model = llama_model_load_from_file(argv[1], llama_model_default_params()); if (!model) return 2;
    auto cp = llama_context_default_params(); cp.n_ctx = 1024; cp.n_batch = cp.n_ubatch = 512; cp.n_seq_max = 8; cp.kv_unified = true; cp.n_threads = cp.n_threads_batch = 2; ctx = llama_init_from_model(model, cp); vocab = llama_model_get_vocab(model); nv = llama_vocab_n_tokens(vocab);
    int nr; while (std::cin >> nr) { auto v = lies(), o = lies(); int n; std::cin >> n; std::vector<std::vector<llama_token>> a; for (int i = 0; i < n; i++) { auto x = tok(wort(), false, false); auto e = tok("<|im_end|>", false, true); x.insert(x.end(), e.begin(), e.end()); a.push_back(x); }
        auto s = werte(v, a), t = werte(o, a); for (int i = 0; i < n; i++) std::cout << s[i] << " " << t[i] << " " << a[i].size() << "\n"; std::cout << std::flush; } }
