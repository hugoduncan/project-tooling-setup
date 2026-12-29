(ns hugoduncan.release
  "Local preparation and notes export. Neither operation publishes."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [hugoduncan.release.notes :as notes]
            [hugoduncan.release.project :as project :refer [git]]
            [hugoduncan.release.readme :as readme])
  (:import [java.time LocalDate ZoneOffset]))

(defn- clean? [directory]
  (str/blank? (git directory "status" "--porcelain" "--untracked-files=all")))

(defn- documents [directory config version]
  (let [read-doc #(slurp (io/file directory %))]
    (cond-> {"CHANGELOG.md" (notes/stamp (read-doc "CHANGELOG.md") version
                                         (LocalDate/now ZoneOffset/UTC))}
      (:readme config) (assoc "README.md" (readme/render (read-doc "README.md") config version)))))

(defn- verify-commit [directory config parent version docs]
  (when-not (= version (project/version directory config false))
    (throw (ex-info "Release commit count changed; inspect local state" {:version version})))
  (when-not (= parent (git directory "show" "-s" "--format=%P" "HEAD"))
    (throw (ex-info "Release history changed; inspect local state" {:version version})))
  (let [paths (set (str/split (git directory "diff" "--name-only" "--no-renames" "-z"
                                   parent "HEAD" "--") #"\u0000"))]
    (when-not (= (set (keys docs)) paths)
      (throw (ex-info "Release changed paths differ; inspect local state"
                      {:version version :paths paths}))))
  (when-not (clean? directory)
    (throw (ex-info "Release worktree or index changed; inspect local state" {:version version})))
  (doseq [[path expected] docs]
    (when-not (= expected (project/git-raw directory "show" (str "HEAD:" path)))
      (throw (ex-info "Release committed document changed; inspect local state"
                      {:version version :path path})))))

(defn prepare [directory]
  (let [{:keys [branch] :as config} (project/settings directory)]
    (when-not (= (str "refs/heads/" branch) (git directory "symbolic-ref" "HEAD"))
      (throw (ex-info (str "Preparation requires " branch) {})))
    (when-not (clean? directory)
      (throw (ex-info "Preparation requires a clean worktree and index" {})))
    (let [parent (git directory "rev-parse" "HEAD")
          version (project/version directory config true)
          docs (documents directory config version)]
      (doseq [[path text] docs]
        (spit (io/file directory path) text))
      (apply git directory "add" "--" (keys docs))
      (apply git directory "commit" "--only" "-m" (str "Release v" version) "--" (keys docs))
      (verify-commit directory config parent version docs)
      {:version version :sha (git directory "rev-parse" "HEAD")})))

(defn write-notes [directory notes-file github-output preview?]
  (let [config (project/settings directory)
        version (project/version directory config false)
        selected (notes/select-notes (project/git-raw directory "show" "HEAD:CHANGELOG.md")
                                     version preview?)
        result {:sha (git directory "rev-parse" "HEAD")
                :version version :tag (str "v" version)
                :source (:source selected)
                :preparation-required (:preparation-required? selected)}]
    (spit notes-file (:body selected))
    (project/append-outputs github-output result)
    result))
