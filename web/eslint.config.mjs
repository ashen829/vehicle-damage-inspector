import eslint from '@eslint/js';
import angular from 'angular-eslint';
import { defineConfig } from 'eslint/config';
import tseslint from 'typescript-eslint';

// Forbids static and lazy imports of paths that match the pattern.
const forbidImports = (pattern, message) => ({
  'no-restricted-imports': ['error', { patterns: [{ regex: pattern, message }] }],
  'no-restricted-syntax': [
    'error',
    { selector: `ImportExpression[source.value=/${pattern.replaceAll('/', '\\/')}/]`, message },
  ],
});

const useSharedUi = 'Import shared code from @vehicle-inspector/ui.';

export default defineConfig(
  { ignores: ['dist/', '.angular/'] },
  { linterOptions: { reportUnusedDisableDirectives: 'error' } },
  {
    files: ['**/*.ts'],
    extends: [
      eslint.configs.recommended,
      tseslint.configs.strictTypeChecked,
      tseslint.configs.stylisticTypeChecked,
      angular.configs.tsRecommended,
    ],
    processor: angular.processInlineTemplates,
    languageOptions: { parserOptions: { projectService: true } },
    rules: {
      '@typescript-eslint/no-extraneous-class': ['error', { allowWithDecorator: true }],
    },
  },
  {
    files: ['**/*.html'],
    extends: [angular.configs.templateRecommended, angular.configs.templateAccessibility],
  },
  {
    files: ['apps/capture/**/*.ts'],
    rules: forbidImports(
      '\\.\\./console(/|$)|apps/console|libs/',
      `Capture must not use the console app. ${useSharedUi}`,
    ),
  },
  {
    files: ['apps/console/**/*.ts'],
    rules: forbidImports(
      '\\.\\./capture(/|$)|apps/capture|libs/',
      `Console must not use the capture app. ${useSharedUi}`,
    ),
  },
  {
    files: ['libs/**/*.ts'],
    rules: forbidImports('apps/', 'Shared code must not depend on an app.'),
  },
);
