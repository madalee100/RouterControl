#!/usr/bin/env node
/**
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 *
 * Automatically synchronizes README.md and docs/wiki/* from the codebase
 * single source of truth (app/build.gradle.kts, CHANGELOG.md, data/drivers/).
 */
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const gradlePath = path.join(root, 'app', 'build.gradle.kts');
const changelogPath = path.join(root, 'CHANGELOG.md');
const readmePath = path.join(root, 'README.md');
const wikiDir = path.join(root, 'docs', 'wiki');
const wikiHomePath = path.join(wikiDir, 'Home.md');
const wikiChangelogPath = path.join(wikiDir, 'Changelog.md');
const driversDir = path.join(root, 'app', 'src', 'main', 'java', 'com', 'routercontrol', 'app', 'data', 'drivers');

const gradle = fs.readFileSync(gradlePath, 'utf8');
const changelog = fs.readFileSync(changelogPath, 'utf8');

const versionName = gradle.match(/versionName\s*=\s*"([^"]+)"/)?.[1] ?? '1.0.0';
const versionCode = gradle.match(/versionCode\s*=\s*(\d+)/)?.[1] ?? '1';
const minSdk = gradle.match(/minSdk\s*=\s*(\d+)/)?.[1] ?? '26';
const targetSdk = gradle.match(/targetSdk\s*=\s*(\d+)/)?.[1] ?? '35';

const driverFolders = fs.existsSync(driversDir)
  ? fs.readdirSync(driversDir, { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name)
  : [];

// Extract latest release heading + up to 4 top bullet points from CHANGELOG.md
const latestSectionMatch = changelog.match(/## \[([^\]]+)\](?: - ([^\r\n]+))?([\s\S]*?)(?=\n## \[|$)/);
const latestReleaseDate = latestSectionMatch?.[2]?.trim() ?? new Date().toISOString().slice(0, 10);
const latestBullets = (latestSectionMatch?.[3] ?? '')
  .split(/\r?\n/)
  .filter((line) => line.trim().startsWith('- '))
  .slice(0, 4)
  .map((line) => line.trim());

function replaceMarkerBlock(content, startMarker, endMarker, replacement) {
  const startIdx = content.indexOf(startMarker);
  const endIdx = content.indexOf(endMarker);
  if (startIdx === -1 || endIdx === -1 || endIdx < startIdx) return content;
  return (
    content.slice(0, startIdx + startMarker.length) +
    '\n' +
    replacement.trim() +
    '\n' +
    content.slice(endIdx)
  );
}

const readmeAutoBlock = [
  `> **Current Version:** \`v${versionName}\` (Build \`${versionCode}\` • Released \`${latestReleaseDate}\`) • **Android:** \`API ${minSdk}–${targetSdk}\` • **Router Drivers:** \`${driverFolders.length}\``,
  `>`,
  `> **What's New in \`v${versionName}\`:**`,
  ...latestBullets.map((b) => `> ${b}`),
].join('\n');

const wikiHomeAutoBlock = [
  `> **Latest Release:** \`v${versionName}\` (Version Code \`${versionCode}\` • \`${latestReleaseDate}\`) • **Android:** \`8.0+ (API ${minSdk}–${targetSdk})\` • **Built-in Drivers:** \`${driverFolders.length}\``,
  `> **Direct APK Download:** [RouterControl-latest.apk](https://github.com/madalee100/RouterControl/releases/latest/download/RouterControl-latest.apk)`,
].join('\n');

const currentReadme = fs.readFileSync(readmePath, 'utf8');
const updatedReadme = replaceMarkerBlock(
  currentReadme,
  '<!-- AUTO-SYNC:START -->',
  '<!-- AUTO-SYNC:END -->',
  readmeAutoBlock
);
if (updatedReadme !== currentReadme) {
  fs.writeFileSync(readmePath, updatedReadme, 'utf8');
  console.log('Updated README.md');
}

const currentWikiHome = fs.readFileSync(wikiHomePath, 'utf8');
const updatedWikiHome = replaceMarkerBlock(
  currentWikiHome,
  '<!-- AUTO-SYNC:START -->',
  '<!-- AUTO-SYNC:END -->',
  wikiHomeAutoBlock
);
if (updatedWikiHome !== currentWikiHome) {
  fs.writeFileSync(wikiHomePath, updatedWikiHome, 'utf8');
  console.log('Updated docs/wiki/Home.md');
}

const wikiChangelogContent = `<!-- Auto-synced from CHANGELOG.md -->\n\n${changelog.trim()}\n`;
fs.writeFileSync(wikiChangelogPath, wikiChangelogContent, 'utf8');
console.log(`Synced docs/wiki/Changelog.md (v${versionName}, ${driverFolders.length} drivers).`);
