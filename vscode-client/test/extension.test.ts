import assert from "node:assert/strict";
import { test } from "node:test";
import { optionsFrom } from "../src/extension";

test("reads prefix, name and languages from package.json", () => {
  const options = optionsFrom({
    antlr4ide: { prefix: "kefax", name: "kefax-lsp" },
    contributes: { languages: [{ id: "kbuild" }, { id: "cmdargs" }] },
  });
  assert.deepEqual(options, { prefix: "kefax", name: "kefax-lsp", languages: ["kbuild", "cmdargs"] });
});

test("the name defaults to the prefix, and no languages to none", () => {
  assert.deepEqual(optionsFrom({ antlr4ide: { prefix: "lua" } }), { prefix: "lua", name: "lua", languages: [] });
});

test("skips languages without an id", () => {
  const options = optionsFrom({ antlr4ide: { prefix: "lua" }, contributes: { languages: [{}, { id: "lua" }] } });
  assert.deepEqual(options.languages, ["lua"]);
});

test("fails without a prefix", () => {
  assert.throws(() => optionsFrom({}), /"antlr4ide": \{ "prefix"/);
  assert.throws(() => optionsFrom(undefined), /"antlr4ide"/);
  assert.throws(() => optionsFrom({ antlr4ide: { prefix: "" } }), /"antlr4ide"/);
});
