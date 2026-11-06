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
const srcDirs = [
    path.join(baseDir, 'src/main/java'),
    path.join(baseDir, 'src/test/java')
];

const replacementRules = [
    // Shared Config & Utils
    [/\bfit\.iuh\.configuration\.BackupProperties\b/g, 'fit.iuh.shared.configuration.BackupProperties'],
    [/\bfit\.iuh\.configuration\.MinioProperties\b/g, 'fit.iuh.shared.configuration.MinioProperties'],
    [/\bfit\.iuh\.configuration\.StorageProperties\b/g, 'fit.iuh.shared.configuration.StorageProperties'],
    [/\bfit\.iuh\.configuration\.SecurityConfig\b/g, 'fit.iuh.shared.configuration.SecurityConfig'],
    [/\bfit\.iuh\.configuration\.RedisConfig\b/g, 'fit.iuh.shared.configuration.RedisConfig'],

    // Shared DTO
    [/\bfit\.iuh\.dto\.response\.ApiResponse\b/g, 'fit.iuh.shared.dto.response.ApiResponse'],
    [/\bfit\.iuh\.dto\.response\.PageResponse\b/g, 'fit.iuh.shared.dto.response.PageResponse'],
    [/\bfit\.iuh\.dto\.response\.auth\./g, 'fit.iuh.shared.dto.response.auth.'],
    [/\bfit\.iuh\.dto\.request\.auth\./g, 'fit.iuh.shared.dto.request.auth.'],
    [/\bfit\.iuh\.dto\.request\.user\./g, 'fit.iuh.shared.dto.request.user.'],

    // Shared Entity
    [/\bfit\.iuh\.entity\.User\b/g, 'fit.iuh.shared.entity.User'],
    [/\bfit\.iuh\.entity\.Role\b/g, 'fit.iuh.shared.entity.Role'],
    [/\bfit\.iuh\.entity\.Permission\b/g, 'fit.iuh.shared.entity.Permission'],
    [/\bfit\.iuh\.entity\.Department\b/g, 'fit.iuh.shared.entity.Department'],

    // Shared Repo
    [/\bfit\.iuh\.repository\.user\./g, 'fit.iuh.shared.repository.user.'],
    [/\bfit\.iuh\.repository\.department\./g, 'fit.iuh.shared.repository.department.'],

    // Shared Exception, Mapper, Service, Validator, Constant
    [/\bfit\.iuh\.exception\./g, 'fit.iuh.shared.exception.'],
    [/\bfit\.iuh\.mapper\.user\./g, 'fit.iuh.shared.mapper.user.'],
    [/\bfit\.iuh\.service\.user\./g, 'fit.iuh.shared.service.user.'],
    [/\bfit\.iuh\.service\.auth\./g, 'fit.iuh.shared.service.auth.'],
    [/\bfit\.iuh\.service\.storage\./g, 'fit.iuh.shared.service.storage.'],
    [/\bfit\.iuh\.service\.admin\./g, 'fit.iuh.shared.service.admin.'],
    [/\bfit\.iuh\.validator\./g, 'fit.iuh.shared.validator.'],
    [/\bfit\.iuh\.constant\./g, 'fit.iuh.shared.constant.'],

    // Shared Controller
    [/\bfit\.iuh\.controller\.user\./g, 'fit.iuh.shared.controller.user.'],
    [/\bfit\.iuh\.controller\.department\./g, 'fit.iuh.shared.controller.department.'],

    // Innovation Controller & DTO
    [/\bfit\.iuh\.controller\.form\./g, 'fit.iuh.innovation.controller.form.'],
    [/\bfit\.iuh\.controller\.innovation\./g, 'fit.iuh.innovation.controller.innovation.'],
    [/\bfit\.iuh\.controller\.council\./g, 'fit.iuh.innovation.controller.council.'],
    [/\bfit\.iuh\.dto\.request\.form\./g, 'fit.iuh.innovation.dto.request.form.'],
    [/\bfit\.iuh\.dto\.request\.innovation\./g, 'fit.iuh.innovation.dto.request.innovation.'],
    [/\bfit\.iuh\.dto\.request\.council\./g, 'fit.iuh.innovation.dto.request.council.'],
    [/\bfit\.iuh\.dto\.response\.form\./g, 'fit.iuh.innovation.dto.response.form.'],
    [/\bfit\.iuh\.dto\.response\.innovation\./g, 'fit.iuh.innovation.dto.response.innovation.'],
    [/\bfit\.iuh\.dto\.response\.council\./g, 'fit.iuh.innovation.dto.response.council.'],
    [/\bfit\.iuh\.dto\.response\.InnovationOperationWindowResponse\b/g, 'fit.iuh.innovation.dto.response.InnovationOperationWindowResponse'],
    [/\bfit\.iuh\.dto\.response\.InnovationResponse\b/g, 'fit.iuh.innovation.dto.response.innovation.InnovationResponse'],
    [/\bfit\.iuh\.dto\.response\.InnovationRoundResponse\b/g, 'fit.iuh.innovation.dto.response.InnovationRoundResponse'],
    [/\bfit\.iuh\.dto\.response\.InnovationRoundCreationResponse\b/g, 'fit.iuh.innovation.dto.response.InnovationRoundCreationResponse'],

    // Innovation Entities
    [/\bfit\.iuh\.entity\.AdminAuditEvent\b/g, 'fit.iuh.innovation.entity.AdminAuditEvent'],
    [/\bfit\.iuh\.entity\.SystemBackup\b/g, 'fit.iuh.innovation.entity.SystemBackup'],
    [/\bfit\.iuh\.entity\.TemplateVersion\b/g, 'fit.iuh.innovation.entity.TemplateVersion'],
    [/\bfit\.iuh\.entity\.FormTemplate\b/g, 'fit.iuh.innovation.entity.FormTemplate'],
    [/\bfit\.iuh\.entity\.FormField\b/g, 'fit.iuh.innovation.entity.FormField'],
    [/\bfit\.iuh\.entity\.FormData\b/g, 'fit.iuh.innovation.entity.FormData'],
    [/\bfit\.iuh\.entity\.GeneratedDocument\b/g, 'fit.iuh.innovation.entity.GeneratedDocument'],
    [/\bfit\.iuh\.entity\.Innovation\b/g, 'fit.iuh.innovation.entity.Innovation'],
    [/\bfit\.iuh\.entity\.InnovationRound\b/g, 'fit.iuh.innovation.entity.InnovationRound'],
    [/\bfit\.iuh\.entity\.InnovationPhase\b/g, 'fit.iuh.innovation.entity.InnovationPhase'],
    [/\bfit\.iuh\.entity\.Council\b/g, 'fit.iuh.innovation.entity.Council'],
    [/\bfit\.iuh\.entity\.CouncilMember\b/g, 'fit.iuh.innovation.entity.CouncilMember'],
    [/\bfit\.iuh\.entity\.CouncilInnovation\b/g, 'fit.iuh.innovation.entity.CouncilInnovation'],
    [/\bfit\.iuh\.entity\.ReviewScore\b/g, 'fit.iuh.innovation.entity.ReviewScore'],
    [/\bfit\.iuh\.entity\.Attachment\b/g, 'fit.iuh.innovation.entity.Attachment'],
    [/\bfit\.iuh\.entity\.CoInnovation\b/g, 'fit.iuh.innovation.entity.CoInnovation'],
    [/\bfit\.iuh\.entity\.enums\./g, 'fit.iuh.innovation.entity.enums.'],

    // Innovation Repos
    [/\bfit\.iuh\.repository\.AdminAuditRepository\b/g, 'fit.iuh.innovation.repository.AdminAuditRepository'],
    [/\bfit\.iuh\.repository\.SystemBackupRepository\b/g, 'fit.iuh.innovation.repository.SystemBackupRepository'],
    [/\bfit\.iuh\.repository\.form\./g, 'fit.iuh.innovation.repository.form.'],
    [/\bfit\.iuh\.repository\.innovation\./g, 'fit.iuh.innovation.repository.innovation.'],
    [/\bfit\.iuh\.repository\.council\./g, 'fit.iuh.innovation.repository.council.'],
    [/\bfit\.iuh\.repository\.AttachmentRepository\b/g, 'fit.iuh.innovation.repository.AttachmentRepository'],
    [/\bfit\.iuh\.repository\.CoInnovationRepository\b/g, 'fit.iuh.innovation.repository.CoInnovationRepository'],

    // Innovation Mappers
    [/\bfit\.iuh\.mapper\.InnovationMapper\b/g, 'fit.iuh.innovation.mapper.InnovationMapper'],
    [/\bfit\.iuh\.mapper\.CouncilMapper\b/g, 'fit.iuh.innovation.mapper.CouncilMapper'],
    [/\bfit\.iuh\.mapper\.InnovationPhaseMapper\b/g, 'fit.iuh.innovation.mapper.InnovationPhaseMapper'],

    // Innovation Services
    [/\bfit\.iuh\.service\.form\.marker\./g, 'fit.iuh.innovation.service.form.marker.'],
    [/\bfit\.iuh\.service\.form\./g, 'fit.iuh.innovation.service.form.'],
    [/\bfit\.iuh\.service\.innovation\./g, 'fit.iuh.innovation.service.innovation.'],
    [/\bfit\.iuh\.service\.council\./g, 'fit.iuh.innovation.service.council.'],
    [/\bfit\.iuh\.util\./g, 'fit.iuh.innovation.util.']
];

for (const srcDir of srcDirs) {
    if (!fs.existsSync(srcDir)) continue;
    const files = walk(srcDir);
    for (const file of files) {
        let content = fs.readFileSync(file, 'utf8');
        const rel = path.relative(srcDir, file);
        const expectedPkg = path.dirname(rel).split(path.sep).join('.');

        // 1. Fix package declaration
        content = content.replace(/^package\s+([^;]+);/m, (match, curPkg) => {
            if (curPkg.trim() !== expectedPkg) {
                console.log(`Fixing package in ${rel}: ${curPkg.trim()} -> ${expectedPkg}`);
                return `package ${expectedPkg};`;
            }
            return match;
        });

        // 2. Fix imports and inline references
        let modified = false;
        for (const [pattern, replacement] of replacementRules) {
            if (pattern.test(content)) {
                content = content.replace(pattern, replacement);
                modified = true;
            }
        }

        fs.writeFileSync(file, content, 'utf8');
    }
}
console.log('Done scanning and fixing packages and imports!');

