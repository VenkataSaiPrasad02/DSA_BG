const TopicIcon = ({ name }) => {
    const label = (name || 'Topic').trim();
    const initials = label
        .split(/\s+/)
        .slice(0, 2)
        .map((word) => word.charAt(0))
        .join('')
        .toUpperCase();
    return (
        <span
            className="practice-topic-icon"
            aria-hidden="true"
        >
            {initials}
        </span>
    );
};

export default TopicIcon;
