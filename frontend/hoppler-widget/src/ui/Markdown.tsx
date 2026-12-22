import ReactMarkdown from 'react-markdown';

/** Renders an answer. No raw HTML and no images; links open in a new tab. */
export function Markdown({ children }: { children: string }) {
    return (
        <div className="hpl-md">
            <ReactMarkdown
                disallowedElements={['img']}
                unwrapDisallowed
                components={{
                    a: ({ href, children: label }) => (
                        <a href={href} target="_blank" rel="noopener noreferrer">
                            {label}
                        </a>
                    ),
                }}
            >
                {children}
            </ReactMarkdown>
        </div>
    );
}
