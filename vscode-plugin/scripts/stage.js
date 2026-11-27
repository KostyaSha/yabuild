const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '../..');
const jar = path.join(root, 'target/yabuild/cli/yabuild.jar');
if (!fs.existsSync(jar)) throw new Error('Build the YABuild CLI with ./yabuildw build //:cli first.');
const target = path.join(root, 'vscode-plugin/target/cli');
fs.mkdirSync(target, { recursive: true });
fs.copyFileSync(jar, path.join(target, 'yabuild.jar'));
fs.copyFileSync(path.join(root, 'LICENSE'), path.join(root, 'vscode-plugin/LICENSE'));
