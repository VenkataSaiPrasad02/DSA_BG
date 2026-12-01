import { useEffect, useRef, useState } from 'react';
import Editor, { loader } from '@monaco-editor/react';
import * as monaco from 'monaco-editor';
import { Link, useLocation, useParams } from 'react-router-dom';
import ProblemMarkdown from '../components/problems/ProblemMarkdown';
import { getProblemBySlug, getProblemErrorMessage } from '../services/problemService';
import {
    getJudgeErrorMessage,
    getProblemLanguageConfig,
    runCode,
    submitCode
} from '../services/judgeService';
import '../styles/ProblemCodingWorkspace.css';

loader.config({ monaco });

const LANGUAGES = [{ id: 'java', label: 'Java' }];
const MIN_TEST_PANEL_HEIGHT = 120;
const MAX_TEST_PANEL_HEIGHT = 420;

const getDraft = (slug, language) =>
    localStorage.getItem(`dsabg:problem-draft:${slug}:${language}`) || '';
const hasDraft = (slug, language) =>
    localStorage.getItem(`dsabg:problem-draft:${slug}:${language}`) !== null;

const ProblemCodingWorkspaceContent = () => {
    const { slug } = useParams();
    const location = useLocation();
    const [retry, setRetry] = useState(0);
    const requestKey = JSON.stringify({ slug, retry });
    const [response, setResponse] = useState({ key: '', problem: null, error: '' });
    const [languageConfig, setLanguageConfig] = useState({ key: '', config: null, error: '' });
    const [configRetry, setConfigRetry] = useState(0);
    const [language, setLanguage] = useState('java');
    const [codeState, setCodeState] = useState(() => ({
        slug,
        language: 'java',
        value: getDraft(slug, 'java')
    }));
    const [activeTestTab, setActiveTestTab] = useState('results');
    const [customInput, setCustomInput] = useState('');
    const [testPanelHeight, setTestPanelHeight] = useState(220);
    const [testPanelCollapsed, setTestPanelCollapsed] = useState(false);
    const [execution, setExecution] = useState({
        status: 'idle',
        response: null,
        error: ''
    });
    const executionInFlight = useRef(false);

    useEffect(() => {
        const controller = new AbortController();
        getProblemBySlug(JSON.parse(requestKey).slug, { signal: controller.signal })
            .then((problem) => {
                if (!controller.signal.aborted) {
                    setResponse({ key: requestKey, problem, error: '' });
                }
            })
            .catch((requestError) => {
                if (!controller.signal.aborted) {
                    setResponse({
                        key: requestKey,
                        problem: null,
                        error: getProblemErrorMessage(requestError)
                    });
                }
            });
        return () => controller.abort();
    }, [requestKey]);

    const loading = response.key !== requestKey;
    const problem = loading ? null : response.problem;
    const error = loading ? '' : response.error;
    const languageLabel = LANGUAGES.find((item) => item.id === language)?.label || language;
    const configRequestKey = problem
        ? JSON.stringify({ problemId: problem.problemId, language: languageLabel, retry: configRetry })
        : '';
    const configLoading = Boolean(configRequestKey) && languageConfig.key !== configRequestKey;
    const config = configLoading ? null : languageConfig.config;
    const configError = configLoading ? '' : languageConfig.error;
    const executionBusy = execution.status === 'run' || execution.status === 'submit';
    const code = codeState.slug === slug && codeState.language === language
        ? codeState.value
        : hasDraft(slug, language)
            ? getDraft(slug, language)
            : config?.starterCode || '';
    const problemUnavailable = !loading && !error && problem?.status !== 'PUBLISHED';
    const examples = problem?.examples || [];
    const previousPath = location.state?.from?.pathname;
    const backToProblems = previousPath?.startsWith('/practice/')
        ? `${previousPath}${location.state.from.search || ''}`
        : problem?.patterns?.[0]
            ? problem.categories?.[0]
                ? `/practice/categories/${encodeURIComponent(problem.categories[0])}/patterns/${encodeURIComponent(problem.patterns[0].slug)}`
                : `/practice/patterns/${encodeURIComponent(problem.patterns[0].slug)}`
            : problem?.categories?.[0]
                ? `/practice/categories/${encodeURIComponent(problem.categories[0])}`
                : '/practice';

    useEffect(() => {
        if (!problem?.problemId) return undefined;

        const controller = new AbortController();
        const key = configRequestKey;
        getProblemLanguageConfig(problem.problemId, languageLabel, { signal: controller.signal })
            .then((problemConfig) => {
                if (!controller.signal.aborted) {
                    setLanguageConfig({ key, config: problemConfig, error: '' });
                }
            })
            .catch((requestError) => {
                if (!controller.signal.aborted) {
                    setLanguageConfig({
                        key,
                        config: null,
                        error: getJudgeErrorMessage(requestError)
                    });
                }
            });

        return () => controller.abort();
    }, [problem?.problemId, configRequestKey, languageLabel]);

    const resizeTestPanel = (event) => {
        if (event.target.closest('button')) return;
        event.preventDefault();
        const handle = event.currentTarget;
        const panel = handle.closest('.problem-workspace-editor-panel');
        if (!panel) return;
        handle.setPointerCapture(event.pointerId);
        const updateHeight = (pointerEvent) => {
            const bounds = panel.getBoundingClientRect();
            const nextHeight = Math.min(
                MAX_TEST_PANEL_HEIGHT,
                Math.max(MIN_TEST_PANEL_HEIGHT, bounds.bottom - pointerEvent.clientY)
            );
            setTestPanelHeight(nextHeight);
            setTestPanelCollapsed(false);
        };
        updateHeight(event);
        const handleMove = (pointerEvent) => updateHeight(pointerEvent);
        const handleUp = () => {
            handle.removeEventListener('pointermove', handleMove);
            handle.removeEventListener('pointerup', handleUp);
            handle.removeEventListener('pointercancel', handleUp);
        };
        handle.addEventListener('pointermove', handleMove);
        handle.addEventListener('pointerup', handleUp);
        handle.addEventListener('pointercancel', handleUp);
    };

    useEffect(() => {
        if (problem
            && config
            && codeState.slug === problem.slug
            && codeState.language === language) {
            localStorage.setItem(
                `dsabg:problem-draft:${problem.slug}:${language}`,
                codeState.value
            );
        }
    }, [problem, config, language, codeState]);

    const changeLanguage = (nextLanguage) => {
        if (!problem) return;
        localStorage.setItem(`dsabg:problem-draft:${problem.slug}:${language}`, code);
        setCodeState({
            slug: problem.slug,
            language: nextLanguage,
            value: getDraft(problem.slug, nextLanguage)
        });
        setLanguage(nextLanguage);
        setExecution({ status: 'idle', response: null, error: '', mode: null });
    };

    const executeCode = async (mode) => {
        if (executionInFlight.current) return;

        setActiveTestTab('results');
        if (!code.trim()) {
            setExecution({
                status: 'error',
                response: null,
                error: 'Add your solution in the editor before running or submitting.',
                mode
            });
            return;
        }
        if (!problem?.problemId) {
            setExecution({
                status: 'error',
                response: null,
                error: 'Problem details are missing an ID. Reload the problem and try again.',
                mode
            });
            return;
        }

        executionInFlight.current = true;
        setExecution({ status: mode, response: null, error: '', mode });
        try {
            const submit = mode === 'submit' ? submitCode : runCode;
            const result = await submit({
                problemId: problem.problemId,
                language: languageLabel,
                sourceCode: code,
                executionMode: mode.toUpperCase()
            });
            setExecution({ status: 'done', response: result, error: '', mode });
        } catch (requestError) {
            setExecution({
                status: 'error',
                response: null,
                error: getJudgeErrorMessage(requestError),
                mode
            });
        } finally {
            executionInFlight.current = false;
        }
    };

    if (loading) {
        return <main className="problem-workspace-state" role="status">Loading coding workspace…</main>;
    }

    if (error || !problem || problemUnavailable) {
        return (
            <main className="problem-workspace-state">
                <p role="alert">
                    {error || (problemUnavailable ? 'This problem is not available.' : 'Problem details are unavailable.')}
                </p>
                <Link to={`/problems/${encodeURIComponent(slug)}`}>Back to problem</Link>
                {error && (
                    <button type="button" onClick={() => setRetry((value) => value + 1)}>
                        Try again
                    </button>
                )}
            </main>
        );
    }

    return (
        <main className="problem-workspace">
            <header className="problem-workspace-header">
                <Link className="problem-workspace-brand" to="/practice" aria-label="DSABG Practice">
                    <span className="problem-workspace-brand-mark">D</span>
                    <span>DSABG <small>Practice</small></span>
                </Link>
                <Link className="problem-workspace-back" to={backToProblems}>
                    <span aria-hidden="true">←</span> Back to problems
                </Link>
                <span className="problem-workspace-context">Coding workspace</span>
            </header>

            <div className="problem-workspace-grid">
                <section className="problem-workspace-description" aria-label="Problem information">
                    <div className="problem-workspace-scroll">
                        <div className="problem-description-heading">
                            <div>
                                <p className="problem-workspace-eyebrow">Problem</p>
                                <h1>{problem.title}</h1>
                            </div>
                            <span className={`practice-difficulty practice-difficulty--${problem.difficulty?.toLowerCase()}`}>
                                {problem.difficulty
                                    ? `${problem.difficulty.charAt(0)}${problem.difficulty.slice(1).toLowerCase()}`
                                    : 'Unknown'}
                            </span>
                        </div>
                        <div className="problem-workspace-tags">
                            {(problem.categories || []).map((category) => (
                                <span className="problem-workspace-tag" key={category}>{category}</span>
                            ))}
                            {(problem.patterns || []).map((pattern) => (
                                <span className="problem-workspace-tag" key={pattern.slug}>
                                    {pattern.name}
                                </span>
                            ))}
                        </div>
                        <section className="problem-workspace-section">
                            <h2>Description</h2>
                            <ProblemMarkdown content={problem.statementMd} />
                        </section>
                        {problem.inputFormat && (
                            <section className="problem-workspace-section">
                                <h2>Input format</h2>
                                <ProblemMarkdown content={problem.inputFormat} />
                            </section>
                        )}
                        {problem.outputFormat && (
                            <section className="problem-workspace-section">
                                <h2>Output format</h2>
                                <ProblemMarkdown content={problem.outputFormat} />
                            </section>
                        )}
                        {examples.length > 0 && (
                            <section className="problem-workspace-section">
                                <h2>Examples</h2>
                                {examples.map((example, index) => (
                                    <article className="workspace-example" key={example.exampleId}>
                                        <h3>Example {example.displayOrder || index + 1}</h3>
                                        <h4>Input</h4>
                                        <pre>{example.inputData}</pre>
                                        <h4>Output</h4>
                                        <pre>{example.expectedOutput}</pre>
                                        {example.explanation && (
                                            <>
                                                <h4>Explanation</h4>
                                                <ProblemMarkdown content={example.explanation} />
                                            </>
                                        )}
                                    </article>
                                ))}
                            </section>
                        )}
                        {problem.constraintsText && (
                            <section className="problem-workspace-section">
                                <h2>Constraints</h2>
                                <ProblemMarkdown content={problem.constraintsText} />
                            </section>
                        )}
                    </div>
                </section>

                <section
                    className={`problem-workspace-editor-panel${testPanelCollapsed ? ' test-panel-collapsed' : ''}`}
                    aria-label="Code editor and test output"
                    style={{
                        '--test-panel-height': testPanelCollapsed ? '0px' : `${testPanelHeight}px`
                    }}
                >
                    <div className="problem-editor-toolbar">
                        <div className="problem-editor-language-control">
                            <label htmlFor="problem-editor-language">Language</label>
                            <select
                                id="problem-editor-language"
                                value={language}
                                onChange={(event) => changeLanguage(event.target.value)}
                                disabled={executionBusy}
                            >
                                {LANGUAGES.map((item) => (
                                    <option key={item.id} value={item.id}>{item.label}</option>
                                ))}
                            </select>
                        </div>
                        <div className="problem-editor-toolbar-actions">
                            <span className="problem-draft-status">
                                {code ? 'Code saved locally' : configLoading ? 'Loading starter code…' : 'Starter code unavailable'}
                            </span>
                            <button
                                className="problem-reset-button"
                                type="button"
                                onClick={() => setCodeState({ slug, language, value: '' })}
                                title="Clear the editor"
                            >
                                <svg viewBox="0 0 20 20" aria-hidden="true">
                                    <path d="M4.5 6.5h11M8 6.5V4.8h4v1.7m2.5 0-.7 9H6.2l-.7-9m3.3 2.2v4.5m2.4-4.5v4.5" />
                                </svg>
                                Reset
                            </button>
                            <button
                                className="problem-run-button"
                                type="button"
                                onClick={() => executeCode('run')}
                                title={configError || 'Run against public test cases'}
                                disabled={executionBusy}
                                aria-busy={execution.status === 'run'}
                            >
                                <svg viewBox="0 0 20 20" aria-hidden="true">
                                    <path d="m7 4.8 8 5.2-8 5.2z" />
                                </svg>
                                {execution.status === 'run' ? 'Running…' : 'Run'}
                            </button>
                            <button
                                className="problem-submit-button"
                                type="button"
                                onClick={() => executeCode('submit')}
                                title={configError || 'Submit against all test cases'}
                                disabled={executionBusy}
                                aria-busy={execution.status === 'submit'}
                            >
                                <svg viewBox="0 0 20 20" aria-hidden="true">
                                    <path d="M10 14.8V5.2m-4 4 4-4 4 4M4.5 15.5h11" />
                                </svg>
                                {execution.status === 'submit' ? 'Submitting…' : 'Submit'}
                            </button>
                        </div>
                    </div>

                    <div className="problem-editor">
                        <Editor
                            height="100%"
                            language={language}
                            theme="vs"
                            value={code}
                            onChange={(value) => setCodeState({
                                slug,
                                language,
                                value: value ?? ''
                            })}
                            loading={<div className="problem-editor-loading">Opening editor…</div>}
                            options={{
                                ariaLabel: `${problem.title} code editor`,
                                automaticLayout: true,
                                fontSize: 14,
                                fontFamily: "'Cascadia Code', 'Fira Code', Consolas, monospace",
                                lineNumbers: 'on',
                                tabSize: 4,
                                autoIndent: 'full',
                                formatOnPaste: true,
                                formatOnType: true,
                                minimap: { enabled: false },
                                scrollBeyondLastLine: false,
                                wordWrap: 'on',
                                padding: { top: 16 }
                            }}
                        />
                    </div>

                    <div
                        className="problem-test-panel-resizer"
                        role="separator"
                        aria-label="Resize test case panel"
                        aria-orientation="horizontal"
                        aria-valuemin={MIN_TEST_PANEL_HEIGHT}
                        aria-valuemax={MAX_TEST_PANEL_HEIGHT}
                        aria-valuenow={testPanelCollapsed ? 0 : testPanelHeight}
                        tabIndex={0}
                        onPointerDown={resizeTestPanel}
                        onKeyDown={(event) => {
                            if (event.key === 'ArrowUp') {
                                setTestPanelHeight((height) => Math.min(MAX_TEST_PANEL_HEIGHT, height + 20));
                                setTestPanelCollapsed(false);
                            } else if (event.key === 'ArrowDown') {
                                setTestPanelHeight((height) => Math.max(MIN_TEST_PANEL_HEIGHT, height - 20));
                                setTestPanelCollapsed(false);
                            }
                        }}
                    >
                        <button
                            className="problem-test-panel-toggle"
                            type="button"
                            onClick={() => setTestPanelCollapsed((collapsed) => !collapsed)}
                            aria-expanded={!testPanelCollapsed}
                        >
                            {testPanelCollapsed ? 'Show test cases' : 'Hide test cases'}
                        </button>
                    </div>
                    <section className="problem-workspace-output" aria-label="Test cases and execution results" aria-live="polite">
                        <div className="problem-output-header">
                            <div className="problem-test-tabs" role="tablist" aria-label="Test results and input">
                                <button
                                    type="button"
                                    role="tab"
                                    aria-selected={activeTestTab === 'results'}
                                    className={activeTestTab === 'results' ? 'is-active' : ''}
                                    onClick={() => setActiveTestTab('results')}
                                >
                                    Test Results
                                </button>
                                <button
                                    type="button"
                                    role="tab"
                                    aria-selected={activeTestTab === 'custom'}
                                    className={activeTestTab === 'custom' ? 'is-active' : ''}
                                    onClick={() => setActiveTestTab('custom')}
                                >
                                    Custom Input
                                </button>
                            </div>
                            {activeTestTab === 'results' && (
                                <span className={`problem-results-unavailable${execution.status === 'done' ? ' problem-results-verdict' : ''}`}>
                                    {execution.status === 'done'
                                        ? execution.response?.verdict || 'Completed'
                                        : execution.status === 'error'
                                            ? 'Error'
                                            : execution.status === 'run' || execution.status === 'submit'
                                                ? 'Running'
                                                : 'Not run'}
                                </span>
                            )}
                        </div>
                        {activeTestTab === 'custom' ? (
                            <>
                                <label className="problem-custom-input-label" htmlFor="problem-custom-input">
                                    Custom input
                                </label>
                                <textarea
                                    id="problem-custom-input"
                                    value={customInput}
                                    onChange={(event) => setCustomInput(event.target.value)}
                                    placeholder="Enter custom input"
                                />
                                <p className="problem-execution-notice">
                                    Custom input is saved locally. Run evaluates the problem&apos;s configured public test cases.
                                </p>
                            </>
                        ) : (
                            <>
                                {configError && (
                                    <div className="problem-execution-error" role="alert">
                                        <span>{configError}</span>
                                        <button type="button" onClick={() => setConfigRetry((value) => value + 1)}>
                                            Retry configuration
                                        </button>
                                    </div>
                                )}
                                {execution.error && (
                                    <p className="problem-execution-error" role="alert">{execution.error}</p>
                                )}
                                {(execution.status === 'run' || execution.status === 'submit') && (
                                    <p className="problem-execution-notice" role="status">
                                        {execution.status === 'run'
                                            ? 'Running public test cases…'
                                            : 'Submitting against all applicable test cases…'}
                                    </p>
                                )}
                                {configLoading && (
                                    <p className="problem-execution-notice" role="status">Loading language configuration…</p>
                                )}
                                {execution.status === 'idle' && !configError && !configLoading && (
                                    <p className="problem-execution-notice">
                                        Run checks the configured public test cases. Submit checks all test cases.
                                    </p>
                                )}
                                {execution.response && (
                                    <>
                                        <div className="problem-test-result-summary">
                                            <strong>{execution.response.verdict}</strong>
                                            <span>
                                                {execution.response.passedTestCases} / {execution.response.totalTestCases} passed
                                            </span>
                                            {execution.response.executionTime != null && (
                                                <span>{execution.response.executionTime} s</span>
                                            )}
                                            {execution.response.memory != null && (
                                                <span>{execution.response.memory} KB</span>
                                            )}
                                        </div>
                                        <div className="problem-case-list">
                                            {(execution.response.testCaseResults || []).map((testCase, index) => (
                                                <article
                                                    className={`problem-case-result${testCase.passed ? ' is-passed' : ' is-failed'}`}
                                                    key={testCase.testCaseId ?? index}
                                                >
                                                    <header>
                                                        <strong>Test case {index + 1}</strong>
                                                        <span>{testCase.status || (testCase.passed ? 'Accepted' : 'Failed')}</span>
                                                    </header>
                                                    {testCase.inputData != null && (
                                                        <div className="problem-case-output">
                                                            <h3>Input</h3>
                                                            <pre>{testCase.inputData}</pre>
                                                        </div>
                                                    )}
                                                    {testCase.expectedOutput != null && (
                                                        <div className="problem-case-output">
                                                            <h3>Expected output</h3>
                                                            <pre>{testCase.expectedOutput}</pre>
                                                        </div>
                                                    )}
                                                    {testCase.actualOutput != null && (
                                                        <div className="problem-case-output">
                                                            <h3>{testCase.status === 'Compilation Error' ? 'Compiler output' : 'Actual output'}</h3>
                                                            <pre>{testCase.actualOutput}</pre>
                                                        </div>
                                                    )}
                                                    <footer>
                                                        {testCase.executionTime != null && <span>{testCase.executionTime} s</span>}
                                                        {testCase.memory != null && <span>{testCase.memory} KB</span>}
                                                    </footer>
                                                </article>
                                            ))}
                                        </div>
                                    </>
                                )}
                            </>
                        )}
                    </section>
                </section>
            </div>
        </main>
    );
};

const ProblemCodingWorkspace = () => {
    const { slug } = useParams();
    return <ProblemCodingWorkspaceContent key={slug} />;
};

export default ProblemCodingWorkspace;
