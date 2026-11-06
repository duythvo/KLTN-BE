const fs = require('fs');
const path = require('path');

function walk(dir, fileList = []) {
    const files = fs.readdirSync(dir);
    for (const file of files) {
        const full = path.join(dir, file);
        if (fs.statSync(full).isDirectory()) {
            walk(full, fileList);
        } else if (file.endsWith('.java')) {
            fileList.push(full);
        }
    }
    return fileList;
}

const baseDir = path.resolve(__dirname, '..');
const testDir = path.join(baseDir, 'src/test/java');

const testReplacements = [
    [/import fit\.iuh\.entity\.\*;/g, 'import fit.iuh.innovation.entity.*;\nimport fit.iuh.shared.entity.*;'],
    [/import fit\.iuh\.entity\.([A-Za-z0-9_]+);/g, (match, cls) => {
        if (['User', 'Role', 'Permission', 'Department'].includes(cls)) {
            return `import fit.iuh.shared.entity.${cls};`;
        }
        return `import fit.iuh.innovation.entity.${cls};`;
    }],
    [/import fit\.iuh\.repository\.\*;/g, 'import fit.iuh.innovation.repository.*;\nimport fit.iuh.innovation.repository.form.*;\nimport fit.iuh.shared.repository.user.*;\nimport fit.iuh.shared.repository.department.*;'],
    [/import fit\.iuh\.repository\.([A-Za-z0-9_]+);/g, (match, cls) => {
        if (['UserRepository', 'RoleRepository', 'DepartmentRepository'].includes(cls)) {
            return `import fit.iuh.shared.repository.${cls};`;
        }
        return `import fit.iuh.innovation.repository.${cls};`;
    }],
    [/import fit\.iuh\.runner\.\*;/g, 'import fit.iuh.shared.runner.*;'],
    [/import fit\.iuh\.runner\.([A-Za-z0-9_]+);/g, 'import fit.iuh.shared.runner.$1;'],
    [/import fit\.iuh\.service\.admin\.\*;/g, 'import fit.iuh.shared.service.admin.*;'],
    [/import fit\.iuh\.service\.admin\.([A-Za-z0-9_]+);/g, 'import fit.iuh.shared.service.admin.$1;'],
    [/import fit\.iuh\.service\.form\.marker\.\*;/g, 'import fit.iuh.innovation.service.form.marker.*;'],
    [/import fit\.iuh\.service\.form\.marker\.([A-Za-z0-9_]+);/g, 'import fit.iuh.innovation.service.form.marker.$1;']
];

const files = walk(testDir);
for (const file of files) {
    let content = fs.readFileSync(file, 'utf8');
    for (const [pattern, replacement] of testReplacements) {
        content = content.replace(pattern, replacement);
    }
    fs.writeFileSync(file, content, 'utf8');
}
console.log('Fixed test imports!');

