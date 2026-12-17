#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';

const roots = ['app/src/main', 'app/src/test'];

function findKtFiles(dir, fileList = []) {
  if (!fs.existsSync(dir)) return fileList;
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  for (const entry of entries) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      findKtFiles(fullPath, fileList);
    } else if (entry.isFile() && entry.name.endsWith('.kt')) {
      fileList.push(fullPath);
    }
  }
  return fileList;
}

const allKtFiles = roots.flatMap(r => findKtFiles(r));

// Known generated Android declarations in com.example
const knownDeclarations = new Set([
  'com.example.R',
  'com.example.BuildConfig'
]);

// Map package -> Set of top-level declaration names
const declarationsByPackage = new Map();

function addDeclaration(pkg, name) {
  if (!name) return;
  if (!declarationsByPackage.has(pkg)) {
    declarationsByPackage.set(pkg, new Set());
  }
  declarationsByPackage.get(pkg).add(name);
  knownDeclarations.add(pkg ? `${pkg}.${name}` : name);
}

// Pass 1: Collect declarations
for (const filePath of allKtFiles) {
  const content = fs.readFileSync(filePath, 'utf8');
  let pkg = '';
  const pkgMatch = content.match(/^\s*package\s+([a-zA-Z0-9_.]+)/m);
  if (pkgMatch) {
    pkg = pkgMatch[1].trim();
  }

  // Also register the file's primary name if it matches PascalCase (e.g. MainActivity.kt -> MainActivity)
  const baseName = path.basename(filePath, '.kt');
  if (/^[A-Z][A-Za-z0-9_]*$/.test(baseName)) {
    addDeclaration(pkg, baseName);
  }

  // Remove multi-line and single-line comments and string literals
  const stripped = content
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\/\/.*$/gm, '')
    .replace(/""".*?"""/gs, '""')
    .replace(/"(?:[^"\\\r\n]|\\.)*"/g, '""')
    .replace(/'(?:[^'\\\r\n]|\\.)*'/g, "''");

  const lines = stripped.split('\n');
  let braceDepth = 0;
  for (let rawLine of lines) {
    const trimmed = rawLine.trim();

    if (braceDepth === 0 && trimmed.length > 0) {
      // Remove annotations like @Composable, @OptIn(...), etc.
      let cleaned = trimmed.replace(/@\w+(?:\([^)]*\))?\s*/g, '').trim();

      // Remove modifier keywords
      const modifiers = [
        'public', 'private', 'internal', 'protected', 'open', 'abstract',
        'sealed', 'data', 'inline', 'value', 'operator', 'infix', 'tailrec',
        'suspend', 'actual', 'expect', 'external'
      ];
      let changed = true;
      while (changed) {
        changed = false;
        for (const mod of modifiers) {
          if (cleaned.startsWith(mod + ' ')) {
            cleaned = cleaned.substring(mod.length + 1).trim();
            changed = true;
          }
        }
      }

      // Check for class, interface, object, enum class, fun interface, typealias
      const typeMatch = cleaned.match(
        /^(?:enum\s+class|fun\s+interface|class|interface|object|typealias)\s+([A-Za-z0-9_]+)/
      );
      if (typeMatch) {
        addDeclaration(pkg, typeMatch[1]);
      } else {
        // Check for function declaration (including extension functions):
        // fun [typeParams] [Receiver.]name(...)
        const funMatch = cleaned.match(
          /^fun(?:\s*<[^>]+>)?\s+(?:[A-Za-z0-9_<>.,?\s]+\.)?([A-Za-z0-9_]+)\s*\(/
        );
        if (funMatch) {
          addDeclaration(pkg, funMatch[1]);
        } else {
          // Check for val / var (including extension properties)
          const propMatch = cleaned.match(
            /^(?:val|var)(?:\s*<[^>]+>)?\s+(?:[A-Za-z0-9_<>.,?\s]+\.)?([A-Za-z0-9_]+)\s*[:=]/
          );
          if (propMatch) {
            addDeclaration(pkg, propMatch[1]);
          }
        }
      }
    }

    // Track brace depth
    for (const ch of trimmed) {
      if (ch === '{') braceDepth++;
      else if (ch === '}') braceDepth = Math.max(0, braceDepth - 1);
    }
  }
}

// Pass 2: Check imports
let totalImports = 0;
const unresolvedImports = [];

for (const filePath of allKtFiles) {
  const content = fs.readFileSync(filePath, 'utf8');
  const importRegex = /^\s*import\s+(com\.example\.[A-Za-z0-9_.]+)/gm;
  let match;
  while ((match = importRegex.exec(content)) !== null) {
    totalImports++;
    const importPath = match[1].trim();
    
    // Check if directly known
    if (knownDeclarations.has(importPath)) {
      continue;
    }

    // Check if it's a member of an imported class/object/enum (e.g. com.example.model.BusStatus.ACTIVE)
    const lastDot = importPath.lastIndexOf('.');
    if (lastDot > 0) {
      const parentPath = importPath.substring(0, lastDot);
      if (knownDeclarations.has(parentPath)) {
        continue;
      }
    }

    // Check if it's a top-level symbol in the target package
    const parts = importPath.split('.');
    const symbol = parts[parts.length - 1];
    const pkg = parts.slice(0, -1).join('.');
    if (declarationsByPackage.has(pkg) && declarationsByPackage.get(pkg).has(symbol)) {
      continue;
    }

    unresolvedImports.push({ file: filePath, importPath });
  }
}

console.log(`files ${allKtFiles.length}, imports ${totalImports}, unresolved ${unresolvedImports.length}`);

if (unresolvedImports.length > 0) {
  console.error('\nUnresolved imports found:');
  for (const u of unresolvedImports) {
    console.error(`  ${u.file}: ${u.importPath}`);
  }
  process.exit(1);
}

process.exit(0);
