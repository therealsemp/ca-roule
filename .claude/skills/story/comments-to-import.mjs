// Converts the threads saved from difit (`difit comment get --format json`) into the import format of
// `difit --comment` / `difit comment add`: each thread becomes a "thread" with its first message, and each
// following message a "reply" at the same position.
//
//   node .claude/skills/story/comments-to-import.mjs .git/story-review/us17.json
import { readFileSync } from "node:fs";

const saved = JSON.parse(readFileSync(process.argv[2], "utf8"));
const comments = [];
for (const thread of saved.threads ?? []) {
  const [first, ...replies] = thread.messages;
  if (!first) continue;
  comments.push({ type: "thread", filePath: thread.filePath, position: thread.position, body: first.body });
  for (const reply of replies) {
    comments.push({ type: "reply", filePath: thread.filePath, position: thread.position, body: reply.body });
  }
}
process.stdout.write(JSON.stringify(comments));
