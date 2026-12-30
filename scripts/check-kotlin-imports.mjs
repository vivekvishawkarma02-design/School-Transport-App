#!/usr/bin/env node
/**
 * Architecture safety net: verifies that every `import com.example.*` across
 * `app/src/main/java` and `app/src/test/java` points to a real declared Kotlin
 * package or symbol (top-level or nested class/object/interface/enum/typealias/
 * fun/val/var, or generated `com.example.R` / `com.example.BuildConfig`).
 *
 * Exits 0 if all imports resolve; exits 1 with exact file:line diagnostics if
 * any broken import is found.
 */

import fs from "node:fs";
import path from "node:path";

const ROOT_DIR = path.resolve(process.argv[2] || ".");
const SOURCE_ROOTS = [
  path.join(ROOT_DIR, "app", "src", "main", "java"),
  path.join(ROOT_DIR, "app", "src", "test", "java"),
];

const GENERATED_SYMBOLS = new Set([
  "com.example.R",
  "com.example.BuildConfig",
]);

function walkKtFiles(dir, out = []) {
  if (!fs.existsSync(dir)) return out;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walkKtFiles(full, out);
    } else if (entry.isFile() && entry.name.endsWith(".kt")) {
      out.push(full);
    }
  }
  return out;
}

/**
 * Strips comments and replaces string/char literal bodies with spaces while
 * preserving newlines so line numbers remain exact and braces inside strings
 * or comments never affect depth tracking.
 */
function stripCommentsAndStrings(src) {
  let out = "";
  let i = 0;
  const n = src.length;
  while (i < n) {
    const ch = src[i];
    const next = i + 1 < n ? src[i + 1] : "";

    // Line comment
    if (ch === "/" && next === "/") {
      i += 2;
      while (i < n && src[i] !== "\n") {
        i++;
      }
      continue;
    }

    // Block comment (Kotlin supports nested block comments)
    if (ch === "/" && next === "*") {
      let depth = 1;
      i += 2;
      while (i < n && depth > 0) {
        if (src[i] === "/" && src[i + 1] === "*") {
          depth++;
          i += 2;
        } else if (src[i] === "*" && src[i + 1] === "/") {
          depth--;
          i += 2;
        } else {
          if (src[i] === "\n") out += "\n";
          i++;
        }
      }
      out += " ";
      continue;
    }

    // Triple-quoted raw string
    if (ch === '"' && src[i + 1] === '"' && src[i + 2] === '"') {
      i += 3;
      out += '""';
      while (i < n) {
        if (src[i] === '"' && src[i + 1] === '"' && src[i + 2] === '"') {
          i += 3;
          break;
        }
        if (src[i] === "\n") out += "\n";
        i++;
      }
      continue;
    }

    // Regular string literal
    if (ch === '"') {
      i++;
      out += '""';
      while (i < n && src[i] !== '"') {
        if (src[i] === "\\") {
          i += 2;
          continue;
        }
        if (src[i] === "\n") out += "\n";
        i++;
      }
      if (i < n) i++;
      continue;
    }

    // Char literal
    if (ch === "'") {
      i++;
      out += "''";
      while (i < n && src[i] !== "'") {
        if (src[i] === "\\") {
          i += 2;
          continue;
        }
        i++;
      }
      if (i < n) i++;
      continue;
    }

    out += ch;
    i++;
  }
  return out;
}

const MODIFIERS =
  "(?:(?:public|private|internal|protected|final|open|abstract|sealed|data|value|inline|noinline|crossinline|inner|enum|annotation|expect|actual|override|lateinit|const|suspend|tailrec|operator|infix|external|companion|vararg)\\s+)*";

const TYPE_DECL_RE = new RegExp(
  `^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${MODIFIERS}(class|fun\\s+interface|interface|object|typealias)\\s+([A-Za-z_][A-Za-z0-9_]*|\`[^\`]+\`)`
);

const COMPANION_RE = new RegExp(
  `^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${MODIFIERS}companion\\s+object(?:\\s+([A-Za-z_][A-Za-z0-9_]*))?`
);

const FUN_DECL_RE = new RegExp(
  `^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${MODIFIERS}fun\\s+(?:<[^>]+>\\s+)?(?:[A-Za-z0-9_.,<>?*\\s]+\\.)?([A-Za-z_][A-Za-z0-9_]*|\`[^\`]+\`)\\s*(?:<[^>]+>)?\\s*\\(`
);

const PROP_DECL_RE = new RegExp(
  `^\\s*(?:@[A-Za-z0-9_.:]+(?:\\([^)]*\\))?\\s*)*${MODIFIERS}(?:val|var)\\s+(?:<[^>]+>\\s+)?(?:[A-Za-z0-9_.,<>?*\\s]+\\.)?([A-Za-z_][A-Za-z0-9_]*|\`[^\`]+\`)\\b`
);

function unquoteIdent(name) {
  return name.startsWith("`") && name.endsWith("`") ? name.slice(1, -1) : name;
}

function indexFile(filePath, packages, symbols) {
  const raw = fs.readFileSync(filePath, "utf8");
  const clean = stripCommentsAndStrings(raw);
  const lines = clean.split("\n");

  let pkg = "";
  const imports = [];

  for (let idx = 0; idx < lines.length; idx++) {
    const line = lines[idx];
    const pkgMatch = line.match(/^\s*package\s+([A-Za-z0-9_.]+)/);
    if (pkgMatch) {
      pkg = pkgMatch[1];
      packages.add(pkg);
      // Also register parent packages
      const parts = pkg.split(".");
      for (let p = 1; p < parts.length; p++) {
        packages.add(parts.slice(0, p).join("."));
      }
      continue;
    }

    const impMatch = line.match(/^\s*import\s+(com\.example\.[A-Za-z0-9_.*]+)(?:\s+as\s+[A-Za-z0-9_`]+)?\s*;?\s*$/);
    if (impMatch) {
      imports.push({
        file: path.relative(ROOT_DIR, filePath),
        line: idx + 1,
        target: impMatch[1],
      });
    }
  }

  if (!pkg) return imports;

  // Track container stack: each entry is { name, depth, isEnum, isCompanion, enumBodyActive }
  const stack = [];
  let braceDepth = 0;
  let pendingContainer = null;

  for (let idx = 0; idx < lines.length; idx++) {
    const line = lines[idx];
    const trimmed = line.trim();

    // Pop any containers whose brace closed on previous line
    while (stack.length > 0 && braceDepth < stack[stack.length - 1].depth) {
      stack.pop();
    }

    const currentContainer = stack.length > 0 ? stack[stack.length - 1] : null;
    const isTopLevel = stack.length === 0 && braceDepth === 0;
    const isDirectMemberOfContainer =
      currentContainer !== null && braceDepth === currentContainer.depth;

    const qualifier = () => {
      const names = stack
        .filter((c) => !c.isCompanion)
        .map((c) => c.name);
      return names.length > 0 ? `${pkg}.${names.join(".")}` : pkg;
    };

    const companionQualifier = () => {
      const names = stack.map((c) => c.name);
      return names.length > 0 ? `${pkg}.${names.join(".")}` : pkg;
    };

    if (isTopLevel || isDirectMemberOfContainer) {
      const compMatch = trimmed.match(COMPANION_RE);
      const typeMatch = !compMatch ? trimmed.match(TYPE_DECL_RE) : null;

      if (compMatch) {
        const compName = compMatch[1] || "Companion";
        const fq = `${qualifier()}.${compName}`;
        symbols.add(fq);
        pendingContainer = {
          name: compName,
          isEnum: false,
          isCompanion: true,
          enumBodyActive: false,
        };
      } else if (typeMatch) {
        const kind = typeMatch[1];
        const name = unquoteIdent(typeMatch[2]);
        const fq = `${qualifier()}.${name}`;
        symbols.add(fq);
        const isEnum = /\benum\s+class\b/.test(trimmed);
        if (kind !== "typealias") {
          pendingContainer = {
            name,
            isEnum,
            isCompanion: false,
            enumBodyActive: isEnum,
          };
        }
      } else {
        const funMatch = trimmed.match(FUN_DECL_RE);
        if (funMatch) {
          const name = unquoteIdent(funMatch[1]);
          symbols.add(`${qualifier()}.${name}`);
          if (currentContainer?.isCompanion) {
            symbols.add(`${companionQualifier()}.${name}`);
          }
        } else {
          const propMatch = trimmed.match(PROP_DECL_RE);
          if (propMatch) {
            const name = unquoteIdent(propMatch[1]);
            symbols.add(`${qualifier()}.${name}`);
            if (currentContainer?.isCompanion) {
              symbols.add(`${companionQualifier()}.${name}`);
            }
          } else if (
            currentContainer?.isEnum &&
            currentContainer.enumBodyActive &&
            trimmed.length > 0 &&
            !trimmed.startsWith("@") &&
            !trimmed.startsWith("}")
          ) {
            // Enum constant declaration(s) before ';'
            const beforeSemi = trimmed.split(";")[0];
            const enumConstMatch = beforeSemi.match(/^([A-Z][A-Za-z0-9_]*)\b/);
            if (enumConstMatch) {
              symbols.add(`${qualifier()}.${enumConstMatch[1]}`);
            }
            if (trimmed.includes(";")) {
              currentContainer.enumBodyActive = false;
            }
          }
        }
      }
    }

    // Update brace depth for this line
    for (let c = 0; c < line.length; c++) {
      if (line[c] === "{") {
        braceDepth++;
        if (pendingContainer) {
          stack.push({ ...pendingContainer, depth: braceDepth });
          pendingContainer = null;
        }
      } else if (line[c] === "}") {
        braceDepth = Math.max(0, braceDepth - 1);
        while (stack.length > 0 && braceDepth < stack[stack.length - 1].depth) {
          stack.pop();
        }
      }
    }

    // If a class had no body (e.g. `data class Foo(val x: Int)`), clear pendingContainer on non-continuation lines
    if (
      pendingContainer &&
      !trimmed.endsWith(",") &&
      !trimmed.endsWith("(") &&
      !trimmed.endsWith(":") &&
      !trimmed.includes("{") &&
      (trimmed.endsWith(")") || trimmed.length === 0)
    ) {
      // Keep pendingContainer if next line opens `{` after constructor `)`
      const nextTrimmed = idx + 1 < lines.length ? lines[idx + 1].trim() : "";
      if (!nextTrimmed.startsWith("{") && !nextTrimmed.startsWith(":") && !nextTrimmed.startsWith("where ")) {
        pendingContainer = null;
      }
    }
  }

  return imports;
}

function isResolved(target, packages, symbols) {
  if (GENERATED_SYMBOLS.has(target)) return true;
  if (target.startsWith("com.example.R.")) return true;

  // Wildcard import: `import com.example.pkg.*` or `import com.example.pkg.Obj.*`
  if (target.endsWith(".*")) {
    const prefix = target.slice(0, -2);
    return packages.has(prefix) || symbols.has(prefix) || GENERATED_SYMBOLS.has(prefix);
  }

  if (symbols.has(target)) return true;

  // Allow Room KSP generated `*_Impl` classes
  const lastDot = target.lastIndexOf(".");
  if (lastDot > 0) {
    const base = target.slice(0, lastDot);
    const leaf = target.slice(lastDot + 1);
    if (leaf.endsWith("_Impl") && symbols.has(`${base}.${leaf.slice(0, -5)}`)) {
      return true;
    }
  }

  return false;
}

function main() {
  const files = [];
  for (const dir of SOURCE_ROOTS) {
    walkKtFiles(dir, files);
  }
  files.sort();

  const packages = new Set();
  const symbols = new Set();
  const allImports = [];

  for (const file of files) {
    const fileImports = indexFile(file, packages, symbols);
    allImports.push(...fileImports);
  }

  const broken = [];
  for (const imp of allImports) {
    if (!isResolved(imp.target, packages, symbols)) {
      broken.push(imp);
    }
  }

  console.log(
    `[kotlin-import-check] files=${files.length} packages=${packages.size} symbols=${symbols.size} importsChecked=${allImports.length} broken=${broken.length}`
  );
  console.log(`files ${files.length}, imports ${allImports.length}, unresolved ${broken.length}`);

  if (broken.length > 0) {
    console.error("FAIL: Found unresolved com.example.* Kotlin imports:");
    for (const b of broken) {
      console.error(`  ${b.file}:${b.line} -> import ${b.target}`);
    }
    process.exit(1);
  }

  console.log("OK: All com.example.* Kotlin imports resolve to declared symbols.");
}

main();
